package com.ottertondev.onebuds.wear.ui

import android.os.Build
import android.text.format.DateFormat
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.CurvedAlignment
import androidx.wear.compose.foundation.CurvedDirection
import androidx.wear.compose.foundation.CurvedLayout
import androidx.wear.compose.foundation.CurvedTextStyle
import androidx.wear.compose.foundation.basicCurvedText
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import com.ottertondev.onebuds.protocol.BudsStatus
import com.ottertondev.onebuds.protocol.EqPreset
import com.ottertondev.onebuds.protocol.NoiseMode
import com.ottertondev.onebuds.wear.R
import com.ottertondev.onebuds.wear.ui.theme.OneBudsColors
import com.ottertondev.onebuds.wear.ui.theme.OneUiSansFontFamily
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
@Composable
private fun CurvedClock(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalTime.now()
            delay(15_000L)
        }
    }
    val text = now.format(DateTimeFormatter.ofPattern(if (is24Hour) "H:mm" else "h:mm a"))
    CurvedLayout(
        modifier = modifier.padding(11.dp),
        anchor = 270f,
        anchorType = androidx.wear.compose.foundation.AnchorType.Center,
        radialAlignment = CurvedAlignment.Radial.Outer,
        angularDirection = CurvedDirection.Angular.Clockwise,
    ) {
        basicCurvedText(
            text = text,
            style = CurvedTextStyle(
                fontSize = 14.sp,
                color = OneBudsColors.TextPrimary,
                fontFamily = OneUiSansFontFamily,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}
@Composable
private fun BudsScreenScaffold(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(OneBudsColors.Background)) {
        content()
        // Paint the pinned clock above the scrolling content and mask the top band
        // so scrolled text never collides with the time.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to OneBudsColors.Background,
                            0.6f to OneBudsColors.Background,
                            1f to Color.Transparent,
                        ),
                    ),
                ),
        )
        CurvedClock(Modifier.fillMaxSize())
    }
}
@Composable
fun BudsNewDisconnectedScreen(onOpenBluetoothSettings: () -> Unit) {
    BudsScreenScaffold {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                fontFamily = OneUiSansFontFamily,
                text = "Galaxy buds",
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Medium,
                color = OneBudsColors.TextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                fontFamily = OneUiSansFontFamily,
                text = "Control your earbuds\nwith your watch.",
                fontSize = 13.5.sp,
                lineHeight = 16.5.sp,
                color = OneBudsColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(17.dp))
            BudsPillButton(
                label = "Bluetooth Settings",
                containerColor = OneBudsColors.PrimaryBlue,
                width = 147.5.dp,
                onClick = onOpenBluetoothSettings,
            )
        }
    }
}
@Composable
fun BudsSavedDisconnectedScreen(
    device: DeviceRecord,
    onConnect: () -> Unit,
    onChangeDevice: () -> Unit,
) {
    BudsScreenScaffold {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                fontFamily = OneUiSansFontFamily,
                text = device.name,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Medium,
                color = OneBudsColors.TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                fontFamily = OneUiSansFontFamily,
                text = "Your earbuds aren't connected\nto your watch.",
                fontSize = 13.5.sp,
                lineHeight = 16.5.sp,
                color = OneBudsColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            BudsPillButton(
                label = "Connect",
                containerColor = OneBudsColors.PrimaryBlue,
                width = 123.5.dp,
                onClick = onConnect,
            )
            Spacer(Modifier.height(6.dp))
            BudsPillButton(
                label = "Change Device",
                containerColor = OneBudsColors.SurfaceCard,
                width = 123.5.dp,
                onClick = onChangeDevice,
            )
        }
    }
}
@Composable
fun BudsAsleepScreen(
    device: DeviceRecord,
    onChangeDevice: () -> Unit,
) {
    BudsScreenScaffold {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                fontFamily = OneUiSansFontFamily,
                text = device.name,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Medium,
                color = OneBudsColors.TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                fontFamily = OneUiSansFontFamily,
                text = "Buds are asleep in the case.\nOpen the case to wake them.",
                fontSize = 13.5.sp,
                lineHeight = 16.5.sp,
                color = OneBudsColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            BudsPillButton(
                label = "Change Device",
                containerColor = OneBudsColors.SurfaceCard,
                width = 123.5.dp,
                onClick = onChangeDevice,
            )
        }
    }
}
@Composable
fun BudsConnectingScreen(
    device: DeviceRecord,
    onChangeDevice: () -> Unit,
) {
    BudsScreenScaffold {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                fontFamily = OneUiSansFontFamily,
                text = device.name,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Medium,
                color = OneBudsColors.TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                fontFamily = OneUiSansFontFamily,
                text = "Your earbuds aren't connected\nto your watch.",
                fontSize = 13.5.sp,
                lineHeight = 16.5.sp,
                color = OneBudsColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(17.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BudsLoadingSpinner(size = 25.5.dp)
                Text(
                    fontFamily = OneUiSansFontFamily,
                    text = "Connecting...",
                    fontSize = 14.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = OneBudsColors.TextPrimary,
                )
            }
            Spacer(Modifier.height(12.dp))
            BudsPillButton(
                label = "Change Device",
                containerColor = OneBudsColors.SurfaceCard,
                width = 123.5.dp,
                onClick = onChangeDevice,
            )
        }
    }
}
@Composable
fun BudsFailedScreen(
    device: DeviceRecord,
    reason: FailureReason,
    onRetry: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onChangeDevice: () -> Unit,
) {
    BudsScreenScaffold {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                fontFamily = OneUiSansFontFamily,
                text = device.name,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Medium,
                color = OneBudsColors.TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                fontFamily = OneUiSansFontFamily,
                text = reason.explanation(device),
                fontSize = 13.5.sp,
                lineHeight = 16.5.sp,
                color = OneBudsColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            if (reason.needsBluetoothSettings) {
                BudsPillButton(
                    label = "Bluetooth Settings",
                    containerColor = OneBudsColors.PrimaryBlue,
                    width = 143.5.dp,
                    onClick = onOpenBluetoothSettings,
                )
            } else {
                BudsPillButton(
                    label = "Try Again",
                    containerColor = OneBudsColors.PrimaryBlue,
                    width = 123.5.dp,
                    onClick = onRetry,
                )
                Spacer(Modifier.height(6.dp))
                BudsPillButton(
                    label = "Change Device",
                    containerColor = OneBudsColors.SurfaceCard,
                    width = 123.5.dp,
                    onClick = onChangeDevice,
                )
            }
        }
    }
}
@Composable
fun BudsChangeDeviceScreen(
    devices: List<DeviceRecord>,
    lastUsed: DeviceRecord?,
    connectingTo: DeviceRecord?,
    onSelect: (DeviceRecord) -> Unit,
) {
    BudsScreenScaffold {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 44.dp, bottom = 24.dp, start = 19.dp, end = 19.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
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
            if (devices.isEmpty()) {
                Spacer(Modifier.height(28.dp))
                Text(
                    fontFamily = OneUiSansFontFamily,
                    text = "No buds have been paired\nwith this watch yet.",
                    fontSize = 14.sp,
                    lineHeight = 17.sp,
                    color = OneBudsColors.TextSecondary,
                    textAlign = TextAlign.Center,
                )
            } else {
                devices.forEach { device ->
                    val isConnecting = connectingTo?.address == device.address
                    BudsDeviceRow(
                        device = device,
                        subLabel = when {
                            isConnecting -> "Connecting..."
                            lastUsed?.address == device.address -> "Last used"
                            else -> null
                        },
                        isConnecting = isConnecting,
                        onClick = { if (!isConnecting) onSelect(device) },
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}
@Composable
private fun BudsDeviceRow(
    device: DeviceRecord,
    subLabel: String?,
    isConnecting: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .widthIn(max = 195.dp)
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(29.dp))
            .background(OneBudsColors.SurfaceCard)
            .clickable(enabled = !isConnecting, role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Box(Modifier.size(35.dp), contentAlignment = Alignment.Center) {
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
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(
                fontFamily = OneUiSansFontFamily,
                text = device.name,
                fontSize = 15.sp,
                lineHeight = 18.sp,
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
                    color = OneBudsColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
@Composable
fun BudsConnectedScreen(
    device: DeviceRecord,
    status: BudsStatus?,
    eqPreset: EqPreset?,
    customEqBands: List<Int>,
    onSetNoiseMode: (NoiseMode) -> Unit,
    onSetConversationDetection: (Boolean) -> Unit,
    onSetEqPreset: (EqPreset) -> Unit,
    onSetCustomEqBands: (List<Int>) -> Unit,
    onSetAncLevel: (Int) -> Unit,
    onSetAmbientVolume: (Int) -> Unit,
    onSetOneEarbudNoiseControl: (Boolean) -> Unit,
    onSetAmbientDuringCalls: (Boolean) -> Unit,
    onSetInEarDetectionForCalls: (Boolean) -> Unit,
    onChangeDevice: () -> Unit,
    onDisconnect: () -> Unit,
    onForgetDevice: () -> Unit,
) {
    val capabilities = BudsModel.from(device).capabilities
    var openLevel by rememberSaveable { mutableStateOf<LevelKind?>(null) }
    var openEqEditor by rememberSaveable { mutableStateOf(false) }
    var oneEarbud by rememberSaveable { mutableStateOf(true) }
    var ambientDuringCalls by rememberSaveable { mutableStateOf(true) }
    var inEarCalls by rememberSaveable { mutableStateOf(true) }
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    val homeScroll = rememberScrollState()
    val homeFocus = remember { FocusRequester() }
    val homeRotary = RotaryScrollableDefaults.behavior(homeScroll)
    LaunchedEffect(openLevel, openEqEditor) {
        if (openLevel == null && !openEqEditor) homeFocus.requestFocus()
    }

    val levelKind = openLevel
    val levelRange = levelKind?.let {
        when (it) {
            LevelKind.ANC -> capabilities.ancLevels
            LevelKind.AMBIENT -> capabilities.ambientLevels
        }
    }
    val showLevel = levelKind != null && levelRange != null
    val showEqEditor = openEqEditor && capabilities.customEqEditor != null
    val sheetVisible = showLevel || showEqEditor

    SubscreenSheet(
        visible = sheetVisible,
        onDismiss = {
            if (showEqEditor) openEqEditor = false else openLevel = null
        },
    ) {
        when {
            showLevel -> BudsLevelScreen(
                kind = levelKind!!,
                level = if (levelKind == LevelKind.ANC) status?.ancLevel else status?.ambientVolume,
                range = levelRange!!,
                onLevelChange = {
                    if (levelKind == LevelKind.ANC) onSetAncLevel(it) else onSetAmbientVolume(it)
                },
                onDismiss = { openLevel = null },
            )
            showEqEditor -> BudsCustomEqScreen(
                bands = customEqBands,
                onBandsChange = onSetCustomEqBands,
                onDismiss = { openEqEditor = false },
            )
        }
    }
    BudsScreenScaffold {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(homeScroll)
                .rotaryScrollable(homeRotary, homeFocus)
                .padding(start = 19.dp, end = 19.dp, top = 44.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                fontFamily = OneUiSansFontFamily,
                text = device.name,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Medium,
                color = OneBudsColors.TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.dp))
            BatteryRow(status)
            Spacer(Modifier.height(5.dp))
            NoiseSlider(
                modes = capabilities.noiseModes,
                selected = status?.noiseMode,
                onSelect = onSetNoiseMode,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                fontFamily = OneUiSansFontFamily,
                text = noiseModeLabel(status?.noiseMode),
                modifier = Modifier.widthIn(max = 180.dp),
                fontSize = 14.sp,
                lineHeight = 17.sp,
                color = OneBudsColors.TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(26.dp))
            val ancRange = capabilities.ancLevels
            val ambientRange = capabilities.ambientLevels
            val showAnc = status?.noiseMode == NoiseMode.CANCELLING && ancRange != null
            val showAmbient = status?.noiseMode == NoiseMode.TRANSPARENT && ambientRange != null
            if (showAnc || showAmbient) {
                SectionTitle("Noise control")
                Spacer(Modifier.height(9.dp))
                if (showAnc && ancRange != null) {
                    NoiseLevelCard(
                        label = "ANC level",
                        kind = LevelKind.ANC,
                        level = status?.ancLevel,
                        range = ancRange,
                        onClick = { openLevel = LevelKind.ANC },
                    )
                }
                if (showAmbient && ambientRange != null) {
                    NoiseLevelCard(
                        label = "Ambient level",
                        kind = LevelKind.AMBIENT,
                        level = status?.ambientVolume,
                        range = ambientRange,
                        onClick = { openLevel = LevelKind.AMBIENT },
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
            if (capabilities.supportsEqPresets) {
                SectionTitle("Equalizer")
                Spacer(Modifier.height(9.dp))
                val presets = if (capabilities.customEqEditor != null) {
                    EqPresets + EqPreset.CUSTOM
                } else {
                    EqPresets
                }
                EqCard(
                    current = eqPreset,
                    presets = presets,
                    onSelect = onSetEqPreset,
                    onOpenCustom = {
                        if (eqPreset != EqPreset.CUSTOM) onSetEqPreset(EqPreset.CUSTOM)
                        openEqEditor = true
                    },
                )
                Spacer(Modifier.height(24.dp))
            }
            SectionTitle("More settings")
            Spacer(Modifier.height(9.dp))
            ToggleCard(
                label = "Noise control\nwith one earbud",
                checked = oneEarbud,
                onCheckedChange = {
                    oneEarbud = it
                    onSetOneEarbudNoiseControl(it)
                },
            )
            Spacer(Modifier.height(8.dp))
            ToggleCard(
                label = "Ambient sound\nduring calls",
                checked = ambientDuringCalls,
                onCheckedChange = {
                    ambientDuringCalls = it
                    onSetAmbientDuringCalls(it)
                },
            )
            Spacer(Modifier.height(8.dp))
            ToggleCard(
                label = "In-ear detection\nfor calls",
                checked = inEarCalls,
                onCheckedChange = {
                    inEarCalls = it
                    onSetInEarDetectionForCalls(it)
                },
            )
            if (capabilities.supportsConversationDetection) {
                Spacer(Modifier.height(8.dp))
                ToggleCard(
                    label = "Conversation detection",
                    checked = status?.conversationDetection == true,
                    onCheckedChange = onSetConversationDetection,
                )
            }
            Spacer(Modifier.height(24.dp))
            SectionTitle("Device")
            Spacer(Modifier.height(9.dp))
            ActionCard(label = "Change device", labelColor = OneBudsColors.TextPrimary, onClick = onChangeDevice)
            Spacer(Modifier.height(8.dp))
            ActionCard(label = "Disconnect", labelColor = OneBudsColors.TextPrimary, onClick = onDisconnect)
            Spacer(Modifier.height(8.dp))
            ActionCard(label = "Forget device", labelColor = OneBudsColors.ForgetRed, onClick = onForgetDevice)
            Spacer(Modifier.height(8.dp))
            ActionCard(label = "About", labelColor = OneBudsColors.TextPrimary, onClick = { aboutOpen = true })
            Spacer(Modifier.height(24.dp))
        }
    }
    if (aboutOpen) {
        AboutOverlay(onDismiss = { aboutOpen = false })
    }
}
@Composable
private fun BatteryRow(status: BudsStatus?) {
    Row(horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        batteryGauges(status).forEach { gauge ->
            BatteryGauge(gauge)
        }
    }
}

@Composable
private fun BatteryGauge(gauge: BatteryGaugeSpec) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.width(51.35.dp).height(44.5.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                drawBatteryGauge(
                    percent = gauge.percent,
                    side = gauge.side,
                    charging = gauge.charging,
                )
            }
            Icon(
                painter = painterResource(
                    if (gauge.usesCaseIcon) {
                        R.drawable.ic_battery_buds_case
                    } else {
                        batteryIconRes(gauge.side)
                    },
                ),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.align(Alignment.Center).size(51.35.dp, 35.1.dp),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (gauge.charging) {
                Icon(
                    painter = painterResource(R.drawable.ic_charging),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp),
                )
            }
            Text(
                fontFamily = OneUiSansFontFamily,
                text = when (gauge.side) {
                    BatteryGaugeSide.CASE -> batteryArcValue(gauge.percent, isCase = true)
                    else -> "${batteryLabel(gauge.side)} \u00B7 ${batteryArcValue(gauge.percent)}"
                },
                fontSize = 14.sp,
                lineHeight = 17.sp,
                color = OneBudsColors.TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

private fun batteryArcValue(percent: Int?, isCase: Boolean = false): String {
    val value = percent
        ?.takeIf { it in 0..100 }
        ?.let { if (isCase) it.takeIf { value -> value > 0 } else it }
    return value?.toString() ?: "--"
}

private fun batteryLabel(side: BatteryGaugeSide): String = when (side) {
    BatteryGaugeSide.LEFT -> "L"
    BatteryGaugeSide.RIGHT -> "R"
    BatteryGaugeSide.CASE -> ""
}

@DrawableRes
private fun batteryIconRes(side: BatteryGaugeSide): Int = when (side) {
    BatteryGaugeSide.LEFT -> R.drawable.ic_battery_buds_left
    BatteryGaugeSide.RIGHT -> R.drawable.ic_battery_buds_right
    BatteryGaugeSide.CASE -> R.drawable.ic_battery_buds_case
}
private fun DrawScope.drawBatteryGauge(
    percent: Int?,
    side: BatteryGaugeSide,
    charging: Boolean = false,
) {
    val stroke = 5.85.dp.toPx()
    val radiusX = 19.2628.dp.toPx()
    val radiusY = 19.2628.dp.toPx()
    val center = Offset(size.width / 2f, 22.25.dp.toPx())
    val topLeft = Offset(center.x - radiusX, center.y - radiusY)
    val arcRect = Rect(topLeft, Size(radiusX * 2f, radiusY * 2f))
    drawPath(
        path = Path().apply { arcTo(arcRect, 135f, 270f, forceMoveTo = true) },
        color = Color.White.copy(alpha = 0.3f),
        style = Stroke(width = stroke, cap = StrokeCap.Round),
    )
    val fraction = when {
        percent == null -> 0f
        side == BatteryGaugeSide.CASE && percent <= 0 -> 0f
        else -> percent.coerceIn(0, 100) / 100f
    }
    if (fraction > 0f) {
        drawPath(
            path = Path().apply { arcTo(arcRect, 135f, 270f * fraction, forceMoveTo = true) },
            color = batteryRingColor(charging),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

internal fun batteryRingColor(charging: Boolean): Color =
    if (charging) OneBudsColors.ChargingGreen else Color.White

@Composable
private fun NoiseSlider(
    modes: List<NoiseMode>,
    selected: NoiseMode?,
    onSelect: (NoiseMode) -> Unit,
) {
    if (modes.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val selectedIndex = modes.indexOf(selected).let { if (it >= 0) it else 0 }
    BoxWithConstraints(Modifier.width(164.dp).height(44.dp)) {
        fun stopX(index: Int): Dp =
            if (modes.size <= 1) maxWidth / 2
            else 10.dp + 120.dp * (index.toFloat() / (modes.size - 1))

        fun nearestIndex(xPx: Float): Int =
            modes.indices.minByOrNull { index ->
                abs(with(density) { (12.dp + stopX(index)).toPx() } - xPx)
            } ?: 0

        val currentOnSelect = rememberUpdatedState(onSelect)
        val dispatch: (Int) -> Unit = { index ->
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            currentOnSelect.value(modes[index])
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .width(140.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(OneBudsColors.SurfaceCard),
        )
        modes.indices.forEach { index ->
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = 12.dp + stopX(index) - 6.dp)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(OneBudsColors.SliderDot),
            )
        }
        val thumbX by animateDpAsState(
            targetValue = 12.dp + stopX(selectedIndex) - 22.dp,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
            label = "noiseThumb",
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = thumbX)
                .size(44.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawPath(
                    path = Path().apply {
                        addOval(Rect(center = center, radius = size.minDimension / 2f))
                    },
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF8064F4), Color(0xFF11B1F3)),
                        center = Offset(size.width * 0.85f, size.height * 0.14f),
                        radius = size.width,
                    ),
                )
            }
            when (modes[selectedIndex]) {
                NoiseMode.OFF -> Icon(
                    painter = painterResource(R.drawable.ic_noise_off),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(27.3.dp),
                )
                NoiseMode.TRANSPARENT -> Icon(
                    painter = painterResource(R.drawable.ic_ambient_waveform),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(27.dp, 20.dp),
                )
                else -> Icon(
                    painter = painterResource(R.drawable.ic_amplify_sound),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(27.3.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(modes) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val start = down.position
                        var axisDecided = false
                        var horizontal = false
                        var gestureIndex = -1
                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (!change.pressed) break
                            if (!axisDecided) {
                                val dx = abs(change.position.x - start.x)
                                val dy = abs(change.position.y - start.y)
                                if (dx > touchSlop || dy > touchSlop) {
                                    axisDecided = true
                                    horizontal = dx >= dy
                                }
                            }
                            if (horizontal) {
                                val nearest = nearestIndex(change.position.x)
                                if (nearest != gestureIndex) {
                                    gestureIndex = nearest
                                    dispatch(nearest)
                                }
                                change.consume()
                            }
                        } while (event.changes.any { it.pressed })

                        if (!axisDecided) {
                            dispatch(nearestIndex(start.x))
                            down.consume()
                        }
                    }
                },
        )
    }
}
@Composable
private fun SectionTitle(text: String) {
    Text(
        fontFamily = OneUiSansFontFamily,
        text = text,
        fontSize = 16.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Medium,
        color = OneBudsColors.TextSecondary,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun NoiseLevelCard(
    label: String,
    kind: LevelKind,
    level: Int?,
    range: IntRange,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .widthIn(max = 195.dp)
            .fillMaxWidth()
            .height(55.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(OneBudsColors.SurfaceCard)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NoiseLevelRing(kind = kind, level = level, range = range)
        Spacer(Modifier.width(8.dp))
        Text(
            fontFamily = OneUiSansFontFamily,
            text = label,
            fontSize = 16.sp,
            lineHeight = 19.sp,
            color = OneBudsColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
@Composable
private fun NoiseLevelRing(kind: LevelKind, level: Int?, range: IntRange) {
    val fraction by animateFloatAsState(
        targetValue = levelFraction(level, range),
        animationSpec = tween(durationMillis = 180),
        label = "noiseLevelRing",
    )
    Box(Modifier.size(32.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 4.dp.toPx()
            val radius = (size.minDimension - stroke) / 2f
            val arcRect = Rect(center = center, radius = radius)
            drawPath(
                path = Path().apply { addOval(arcRect) },
                color = OneBudsColors.RingTrack,
                style = Stroke(stroke),
            )
            drawLevelProgress(
                arcRect = arcRect,
                stroke = stroke,
                fraction = fraction,
                color = levelRingColor(level, range),
                startDegrees = CardRingStartDegrees,
                sweepDegrees = CardRingSweepDegrees,
            )
        }
        when (kind) {
            LevelKind.ANC -> Icon(
                painter = painterResource(R.drawable.ic_amplify_sound),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.align(Alignment.Center).size(20.dp),
            )
            LevelKind.AMBIENT -> Icon(
                painter = painterResource(R.drawable.ic_ambient_waveform),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.align(Alignment.Center).size(15.72.dp, 11.48.dp),
            )
        }
    }
}
private val EqPresets = listOf(
    EqPreset.NORMAL,
    EqPreset.BASS_BOOST,
    EqPreset.SOFT,
    EqPreset.DYNAMIC,
    EqPreset.CLEAR,
    EqPreset.TREBLE_BOOST,
)

@Composable
private fun EqCard(
    current: EqPreset?,
    presets: List<EqPreset>,
    onSelect: (EqPreset) -> Unit,
    onOpenCustom: () -> Unit,
) {
    Column(
        modifier = Modifier
            .widthIn(max = 195.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(OneBudsColors.SurfaceCard),
    ) {
        presets.forEachIndexed { index, preset ->
            Box(Modifier.fillMaxWidth().height(58.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(role = Role.RadioButton) {
                            if (preset == EqPreset.CUSTOM) onOpenCustom() else onSelect(preset)
                        }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EqRadio(selected = current == preset)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        fontFamily = OneUiSansFontFamily,
                        text = preset.label,
                        fontSize = 16.sp,
                        lineHeight = 19.sp,
                        color = OneBudsColors.TextPrimary,
                    )
                }
                if (index != presets.lastIndex) {
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 48.dp, end = 16.dp)
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(OneBudsColors.Divider),
                    )
                }
            }
        }
    }
}

@Composable
private fun EqRadio(selected: Boolean) {
    Canvas(Modifier.size(20.dp)) {
        val stroke = 1.dp.toPx()
        drawPath(
            path = Path().apply {
                addOval(Rect(center = center, radius = size.minDimension / 2f - stroke / 2f))
            },
            color = if (selected) OneBudsColors.PrimaryBlue else OneBudsColors.RadioOutline,
            style = Stroke(stroke),
        )
        if (selected) {
            drawPath(
                path = Path().apply { addOval(Rect(center = center, radius = 5.5.dp.toPx())) },
                color = OneBudsColors.PrimaryBlue,
            )
        }
    }
}
@Composable
private fun ToggleCard(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .widthIn(max = 195.dp)
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(29.dp))
            .background(OneBudsColors.SurfaceCard)
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            fontFamily = OneUiSansFontFamily,
            text = label,
            modifier = Modifier.weight(1f),
            fontSize = 15.sp,
            lineHeight = 18.sp,
            color = OneBudsColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(8.dp))
        ToggleSwitch(checked = checked)
    }
}

@Composable
private fun ToggleSwitch(checked: Boolean) {
    val offset by animateDpAsState(
        targetValue = if (checked) 16.dp else 0.dp,
        label = "toggleKnob",
    )
    Box(
        modifier = Modifier
            .width(38.dp)
            .height(22.dp)
            .clip(CircleShape)
            .background(if (checked) OneBudsColors.PrimaryBlue else OneBudsColors.ToggleOffTrack),
    ) {
        Box(
            modifier = Modifier
                .offset(x = offset)
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}
@Composable
private fun ActionCard(label: String, labelColor: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .widthIn(max = 195.dp)
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(29.dp))
            .background(OneBudsColors.SurfaceCard)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            fontFamily = OneUiSansFontFamily,
            text = label,
            fontSize = 16.sp,
            lineHeight = 19.sp,
            color = labelColor,
        )
    }
}

@Composable
private fun BudsPillButton(
    label: String,
    containerColor: Color,
    width: Dp,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(37.5.dp)
            .clip(RoundedCornerShape(30.dp))
            .background(containerColor)
            .clickable(role = Role.Button, onClick = onClick),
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
        )
    }
}
@Composable
fun BudsOneBudNotice(
    noticeId: Long,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(noticeId) {
        delay(4_000L)
        onDismiss()
    }
    Box(
        modifier = modifier
            .widthIn(max = 195.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(OneBudsColors.SurfaceCard)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            fontFamily = OneUiSansFontFamily,
            text = "One bud worn, ANC may not apply",
            fontSize = 12.sp,
            lineHeight = 15.sp,
            color = OneBudsColors.TextPrimary,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Sheet transition for the connected-screen subscreens (ANC level, Ambient
 * level, custom EQ). The sheet overlays the still-composed home screen:
 * entering animates in with the Wear slide/scale/fade sheet motion, and back
 * dismisses it with Android predictive back where the platform reports
 * progress (exit motion on a plain button back). Gesture progress is read
 * only inside the graphicsLayer block, so a swipe-back frame updates the
 * layer transform without recomposing home or sheet content.
 */
@Composable
private fun SubscreenSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val progress = remember { Animatable(0f) }
    var composed by remember { mutableStateOf(visible) }
    val dismiss = rememberUpdatedState(onDismiss)

    LaunchedEffect(visible) {
        if (visible) {
            composed = true
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = SubscreenEnterDurationMillis,
                    easing = SubscreenEnterEasing,
                ),
            )
        }
    }
    PredictiveBackHandler(enabled = visible) { events ->
        try {
            events.collect { event -> progress.snapTo(backProgress(event)) }
            dismiss.value()
        } catch (cancelled: CancellationException) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
            throw cancelled
        }
    }
    if (composed) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = progress.value.coerceIn(0f, 1f)
                    val scaleP = sheetEased(p / SheetScalePortion)
                    val alphaP = sheetEased(p / SheetFadePortion)
                    val scale = sheetLerp(SheetEnterScale, 1f, scaleP)
                    scaleX = scale
                    scaleY = scale
                    alpha = sheetLerp(0f, 1f, alphaP)
                    translationX = size.width * (1f - sheetEased(p)) / SheetSlideDivisor
                    clip = true
                    shape = CircleShape
                },
        ) {
            content()
        }

        LaunchedEffect(visible, composed) {
            if (!visible) {
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = SubscreenExitDurationMillis,
                        easing = FastOutLinearInEasing,
                    ),
                )
                composed = false
            }
        }
    }
}
/** Commit-only predictive back: used where there is no sheet to drag. */
@Composable
private fun CommitOnlyBack(untilCommit: () -> Unit) {
    val commit = rememberUpdatedState(untilCommit)
    PredictiveBackHandler { events ->
        events.collect { }
        commit.value()
    }
}

internal fun backProgress(event: BackEventCompat): Float =
    if (event.swipeEdge == BackEventCompat.EDGE_RIGHT) 1f - event.progress else event.progress

internal fun sheetEased(fraction: Float): Float =
    SubscreenEnterEasing.transform(fraction.coerceIn(0f, 1f))

internal fun sheetLerp(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

internal const val SubscreenEnterDurationMillis = 300
internal const val SubscreenExitDurationMillis = 200
internal const val SheetEnterScale = 0.75f
internal const val SheetScalePortion = 0.75f
internal const val SheetFadePortion = 0.25f
internal const val SheetSlideDivisor = 2f
internal val SubscreenEnterEasing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
internal val SubscreenExitEasing = FastOutSlowInEasing

@Composable
private fun AboutOverlay(onDismiss: () -> Unit) {
    CommitOnlyBack(onDismiss)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.92f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 195.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(OneBudsColors.SurfaceCard)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                fontFamily = OneUiSansFontFamily,
                text = "About",
                fontSize = 16.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
                color = OneBudsColors.TextPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                fontFamily = OneUiSansFontFamily,
                text = "Galaxy buds",
                fontSize = 16.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
                color = OneBudsColors.TextPrimary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                fontFamily = OneUiSansFontFamily,
                text = "Based on BudBuddy by BenEgeDeniz",
                fontSize = 12.sp,
                lineHeight = 15.sp,
                color = OneBudsColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
            Text(
                fontFamily = OneUiSansFontFamily,
                text = "Licensed under GPLv3",
                fontSize = 12.sp,
                lineHeight = 15.sp,
                color = OneBudsColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            BudsPillButton(
                label = "Close",
                containerColor = OneBudsColors.PrimaryBlue,
                width = 96.dp,
                onClick = onDismiss,
            )
        }
    }
}
@Composable
private fun BudsLevelScreen(
    kind: LevelKind,
    level: Int?,
    range: IntRange,
    onLevelChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val standardStepper = remember(density) {
        RotaryStepAccumulator(
            stepSize = with(density) { RotaryTravelPerStep.toPx() },
            jitterClamp = with(density) { RotaryJitterClamp.toPx() },
        )
    }
    val genericStepper = remember {
        RotaryStepAccumulator(GenericRotaryTravelPerStep, GenericRotaryJitterClamp)
    }
    val focusRequester = remember { FocusRequester() }
    var interacting by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }
    val current = (level ?: range.first).coerceIn(range.first, range.last)
    var pendingLevel by remember { mutableIntStateOf(current) }
    LaunchedEffect(current) { pendingLevel = current }
    val changeLevel = rememberUpdatedState(onLevelChange)
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    fun applyRotaryStep(steps: Int) {
        if (steps == 0) return
        val next = (pendingLevel + if (steps > 0) 1 else -1)
            .coerceIn(range.first, range.last)
        if (next != pendingLevel) {
            pendingLevel = next
            changeLevel.value(next)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    DisposableEffect(range) {
        RotaryLevelInput.register { delta ->
            applyRotaryStep(genericStepper.add(delta))
            interactionTick++
            true
        }
        onDispose {
            RotaryLevelInput.register(null)
            genericStepper.reset()
        }
    }
    LaunchedEffect(interactionTick) {
        if (interactionTick > 0) {
            interacting = true
            delay(900)
            interacting = false
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OneBudsColors.Background)
            .onRotaryScrollEvent { event ->
                applyRotaryStep(standardStepper.add(event.verticalScrollPixels))
                interactionTick++
                true
            }
            .focusRequester(focusRequester)
            .focusable()
            .pointerInput(kind, range) {
                val centerY = LevelArcCenterY.toPx()
                val radius = LevelArcRadius.toPx()
                val halfStroke = LevelArcStroke.toPx() / 2f
                val touchSlop = 10.dp.toPx()
                val inner = radius - halfStroke - touchSlop
                val outer = radius + halfStroke + touchSlop
                fun levelAt(position: Offset): Int? {
                    val dx = position.x - size.width / 2f
                    val dy = position.y - centerY
                    val distance = hypot(dx, dy)
                    if (distance !in inner..outer) return null
                    val angle = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
                    return levelForArcFraction(gaugeAngleFraction(angle), range)
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var last = levelAt(down.position) ?: return@awaitEachGesture
                    if (last != pendingLevel) {
                        pendingLevel = last
                        changeLevel.value(last)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    down.consume()
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        val next = levelAt(change.position)
                        if (next != null && next != last) {
                            last = next
                            pendingLevel = next
                            changeLevel.value(next)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        change.consume()
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        LevelArc(level = current, range = range, interacting = interacting)
        when (kind) {
            LevelKind.ANC -> Icon(
                painter = painterResource(R.drawable.ic_amplify_sound),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = (-3.4).dp)
                    .size(43.2.dp),
            )
            LevelKind.AMBIENT -> Icon(
                painter = painterResource(R.drawable.ic_ambient_waveform),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = (-9).dp)
                    .size(38.88.dp, 28.8.dp),
            )
        }
        Text(
            fontFamily = OneUiSansFontFamily,
            text = kind.title,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 194.dp),
            fontSize = 16.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.Medium,
            color = OneBudsColors.TextPrimary,
        )
        if (watchInputKind() == WatchInputKind.CROWN) {
            CrownIndicator(
                active = interacting,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}
private val EqSliderHeight = 73.dp
private val EqSliderTrackInset = 6.dp
private val EqSliderThumbSize = 12.dp

private fun formatEqGain(value: Int): String {
    val gain = ConfirmedCustomEqLayout.clamp(value)
    return if (gain > 0) "+$gain" else gain.toString()
}

private fun eqBandTitle(index: Int): String {
    val label = ConfirmedCustomEqLayout.labels.getOrElse(index) { "63" }
    return if (label.endsWith("k")) "${label.dropLast(1)} kHz" else "$label Hz"
}

@Composable
private fun BudsCustomEqScreen(
    bands: List<Int>,
    onBandsChange: (List<Int>) -> Unit,
    onDismiss: () -> Unit,
) {
    val layout = ConfirmedCustomEqLayout
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val normalizedBands = remember(bands) { layout.normalize(bands) }
    var currentBands by remember { mutableStateOf(normalizedBands) }
    LaunchedEffect(normalizedBands) {
        if (normalizedBands != currentBands) currentBands = normalizedBands
    }
    var selectedBand by rememberSaveable { mutableStateOf(4) }
    var interacting by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }
    val standardStepper = remember(density) {
        RotaryStepAccumulator(
            stepSize = with(density) { RotaryTravelPerStep.toPx() },
            jitterClamp = with(density) { RotaryJitterClamp.toPx() },
        )
    }
    val genericStepper = remember {
        RotaryStepAccumulator(GenericRotaryTravelPerStep, GenericRotaryJitterClamp)
    }
    val focusRequester = remember { FocusRequester() }
    val changeBands = rememberUpdatedState(onBandsChange)

    fun applyBandGain(index: Int, gain: Int) {
        val next = currentBands.toMutableList().also { it[index] = layout.clamp(gain) }
        if (next == currentBands) return
        currentBands = next
        changeBands.value(next)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun applyRotaryStep(steps: Int) {
        if (steps == 0) return
        val delta = if (steps > 0) 1 else -1
        applyBandGain(selectedBand, currentBands[selectedBand] + delta)
    }

    DisposableEffect(Unit) {
        RotaryLevelInput.register { delta ->
            applyRotaryStep(genericStepper.add(delta))
            interactionTick++
            true
        }
        onDispose {
            RotaryLevelInput.register(null)
            genericStepper.reset()
        }
    }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    LaunchedEffect(interactionTick) {
        if (interactionTick > 0) {
            interacting = true
            delay(900)
            interacting = false
        }
    }
    BudsScreenScaffold {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .onRotaryScrollEvent { event ->
                    applyRotaryStep(standardStepper.add(event.verticalScrollPixels))
                    interactionTick++
                    true
                }
                .focusRequester(focusRequester)
                .focusable()
                .padding(start = 19.dp, end = 19.dp, top = 46.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                fontFamily = OneUiSansFontFamily,
                text = "Custom EQ",
                fontSize = 16.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
                color = OneBudsColors.TextPrimary,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                fontFamily = OneUiSansFontFamily,
                text = "${eqBandTitle(selectedBand)}  ${formatEqGain(currentBands[selectedBand])} dB",
                fontSize = 11.sp,
                lineHeight = 13.sp,
                color = OneBudsColors.TextSecondary,
            )
            Spacer(Modifier.height(5.dp))
            Column(
                modifier = Modifier
                    .widthIn(max = 195.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(OneBudsColors.SurfaceCard)
                    .padding(start = 5.dp, end = 5.dp, top = 7.dp, bottom = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(EqSliderHeight),
                ) {
                    for (index in 0 until layout.bandCount) {
                        CustomEqBandSlider(
                            gain = currentBands[index],
                            selected = index == selectedBand,
                            onSelect = { selectedBand = index },
                            onGainChange = { gain -> applyBandGain(index, gain) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
                Spacer(Modifier.height(1.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (index in 0 until layout.bandCount) {
                        Text(
                            fontFamily = OneUiSansFontFamily,
                            text = layout.labels[index],
                            modifier = Modifier.weight(1f),
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            color = if (index == selectedBand) {
                                OneBudsColors.TextPrimary
                            } else {
                                OneBudsColors.TextSecondary
                            },
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        if (watchInputKind() == WatchInputKind.CROWN) {
            CrownIndicator(
                active = interacting,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}
@Composable
private fun CustomEqBandSlider(
    gain: Int,
    selected: Boolean,
    onSelect: () -> Unit,
    onGainChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val layout = ConfirmedCustomEqLayout
    val density = LocalDensity.current
    val currentGain = rememberUpdatedState(gain)
    val currentOnSelect = rememberUpdatedState(onSelect)
    val currentOnGainChange = rememberUpdatedState(onGainChange)
    val thumbY = EqSliderTrackInset + (EqSliderHeight - EqSliderTrackInset * 2f) *
        fractionForGain(layout, gain)
    val centerY = EqSliderHeight / 2f
    val fillTop = if (thumbY < centerY) thumbY else centerY
    val fillHeight = if (thumbY >= centerY) thumbY - centerY else centerY - thumbY
    Box(
        modifier = modifier.pointerInput(Unit) {
            val inset = with(density) { EqSliderTrackInset.toPx() }
            val heightPx = size.height.toFloat()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                currentOnSelect.value()
                var last = gainForHeight(layout, down.position.y - inset, heightPx - inset * 2f)
                if (last != currentGain.value) currentOnGainChange.value(last)
                down.consume()
                do {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull() ?: break
                    if (!change.pressed) break
                    val next = gainForHeight(
                        layout,
                        change.position.y - inset,
                        heightPx - inset * 2f,
                    )
                    if (next != last) {
                        last = next
                        currentOnGainChange.value(next)
                    }
                    change.consume()
                } while (event.changes.any { it.pressed })
            }
        },
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = EqSliderTrackInset)
                .width(4.dp)
                .height(EqSliderHeight - EqSliderTrackInset * 2f)
                .clip(CircleShape)
                .background(OneBudsColors.RingTrack),
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = centerY - 0.5.dp)
                .width(10.dp)
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.35f)),
        )
        if (fillHeight > 0.dp) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = fillTop)
                    .width(4.dp)
                    .height(fillHeight)
                    .clip(CircleShape)
                    .background(
                        if (selected) {
                            OneBudsColors.PrimaryBlue
                        } else {
                            Color.White.copy(alpha = 0.45f)
                        },
                    ),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = thumbY - EqSliderThumbSize / 2f)
                .size(EqSliderThumbSize)
                .clip(CircleShape)
                .background(
                    if (selected) {
                        OneBudsColors.PrimaryBlue
                    } else {
                        Color.White.copy(alpha = 0.75f)
                    },
                ),
        )
    }
}
private val LevelArcCenterY = 116.25.dp
private val LevelArcRadius = 66.dp
private val LevelArcStroke = 21.06.dp

// One level step needs twice the travel the old 40 dp threshold used; the
// clamp swallows sub-detent jitter. Generic-motion crowns report detents as
// +-1, so two detents are one step there.
private val RotaryTravelPerStep = 80.dp
private val RotaryJitterClamp = 0.5.dp
private const val GenericRotaryTravelPerStep = 2f
private const val GenericRotaryJitterClamp = 0.1f
internal const val CardRingStartDegrees = 270f
internal const val CardRingSweepDegrees = -360f
internal const val GaugeRingStartDegrees = 154.6f
internal const val GaugeRingSweepDegrees = 230.6f
internal const val LevelZeroDotSweepDegrees = 3.6f

@Composable
private fun LevelArc(
    level: Int?,
    range: IntRange,
    interacting: Boolean,
) {
    val watchKind = watchInputKind()
    val fraction by animateFloatAsState(
        targetValue = levelFraction(level, range),
        animationSpec = tween(durationMillis = 180),
        label = "levelArc",
    )
    Canvas(Modifier.fillMaxSize()) {
        val stroke = LevelArcStroke.toPx()
        val radius = LevelArcRadius.toPx()
        val arcCenter = Offset(size.width / 2f, LevelArcCenterY.toPx())
        val arcRect = Rect(center = arcCenter, radius = radius)
        drawPath(
            path = Path().apply {
                arcTo(arcRect, GaugeRingStartDegrees, GaugeRingSweepDegrees, forceMoveTo = true)
            },
            color = Color.White.copy(alpha = 0.3f),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawLevelProgress(
            arcRect = arcRect,
            stroke = stroke,
            fraction = fraction,
            color = levelRingColor(level, range),
            startDegrees = GaugeRingStartDegrees,
            sweepDegrees = GaugeRingSweepDegrees,
        )
        if (watchKind == WatchInputKind.BEZEL && interacting) {
            drawBezelTicks(level = level, range = range)
        }
    }
}
private fun DrawScope.drawLevelProgress(
    arcRect: Rect,
    stroke: Float,
    fraction: Float,
    color: Color,
    startDegrees: Float,
    sweepDegrees: Float,
) {
    when {
        fraction >= 1f && abs(sweepDegrees) >= 360f -> drawPath(
            path = Path().apply { addOval(arcRect) },
            color = color,
            style = Stroke(width = stroke),
        )
        fraction >= 1f -> drawPath(
            path = Path().apply {
                arcTo(arcRect, startDegrees, sweepDegrees, forceMoveTo = true)
            },
            color = color,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        fraction > 0f -> drawPath(
            path = Path().apply {
                arcTo(
                    arcRect,
                    startDegrees,
                    sweepDegrees * fraction,
                    forceMoveTo = true,
                )
            },
            color = color,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        else -> drawPath(
            path = Path().apply {
                arcTo(
                    arcRect,
                    startDegrees - LevelZeroDotSweepDegrees / 2f,
                    LevelZeroDotSweepDegrees,
                    forceMoveTo = true,
                )
            },
            color = OneBudsColors.PrimaryBlue,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

private fun levelRingColor(level: Int?, range: IntRange): Color =
    if (isMaxZone(level, range)) OneBudsColors.MaxLevelOrange else OneBudsColors.PrimaryBlue
private fun DrawScope.drawBezelTicks(level: Int?, range: IntRange) {
    val count = range.last - range.first + 1
    if (count <= 1) return
    val currentIndex = ((level ?: range.first) - range.first).coerceIn(0, count - 1)
    val outer = size.minDimension / 2f - 1.dp.toPx()
    val inner = outer - 10.dp.toPx()
    val thickness = 5.dp.toPx()
    for (index in 0 until count) {
        val fraction = index.toFloat() / (count - 1)
        val radians = Math.toRadians((135f + 270f * fraction).toDouble())
        val direction = Offset(cos(radians).toFloat(), sin(radians).toFloat())
        val color = when (tickZone(index, currentIndex, count)) {
            TickZone.CURRENT -> Color.White
            TickZone.PAST_NORMAL -> OneBudsColors.PrimaryBlue
            TickZone.PAST_MAX -> OneBudsColors.MaxLevelOrange
            TickZone.FUTURE -> Color.White.copy(alpha = 0.3f)
        }
        drawLine(
            color = color,
            start = center + direction * outer,
            end = center + direction * inner,
            strokeWidth = thickness,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun CrownIndicator(active: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .offset(x = 4.dp)
            .width(13.dp)
            .height(51.dp),
    ) {
        if (active) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(topStart = 7.5.dp, bottomStart = 7.5.dp))
                    .background(OneBudsColors.CrownBlueDim),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(11.dp)
                .height(46.5.dp)
                .clip(RoundedCornerShape(topStart = 7.5.dp, bottomStart = 7.5.dp))
                .background(if (active) OneBudsColors.PrimaryBlue else OneBudsColors.CrownBlueDim),
        )
    }
}
internal enum class LevelKind(val title: String) {
    ANC("ANC level"),
    AMBIENT("Ambient volume"),
}

internal enum class WatchInputKind { CROWN, BEZEL }

internal enum class TickZone { CURRENT, PAST_NORMAL, PAST_MAX, FUTURE }

internal fun watchInputKind(manufacturer: String = Build.MANUFACTURER): WatchInputKind =
    if (manufacturer.equals("samsung", ignoreCase = true)) WatchInputKind.BEZEL else WatchInputKind.CROWN

internal fun noiseModeLabel(mode: NoiseMode?): String = when (mode) {
    NoiseMode.OFF -> "Off"
    NoiseMode.CANCELLING -> "Active Noise cancelling mode"
    NoiseMode.TRANSPARENT -> "Ambient sound"
    NoiseMode.ADAPTIVE -> "Adaptive"
    null -> "Noise control"
}

internal fun levelFraction(level: Int?, range: IntRange): Float {
    if (level == null) return 0f
    val span = (range.last - range.first).coerceAtLeast(1)
    return ((level - range.first).toFloat() / span).coerceIn(0f, 1f)
}

internal fun cardRingAngleFraction(angleDegrees: Float): Float {
    val relative = ((CardRingStartDegrees - angleDegrees) % 360f + 360f) % 360f
    return relative / 360f
}

internal fun gaugeAngleFraction(angleDegrees: Float): Float {
    val relative = ((angleDegrees - GaugeRingStartDegrees) % 360f + 360f) % 360f
    val gap = 360f - GaugeRingSweepDegrees
    return when {
        relative <= GaugeRingSweepDegrees -> relative / GaugeRingSweepDegrees
        relative <= GaugeRingSweepDegrees + gap / 2f -> 1f
        else -> 0f
    }
}

/** First step of the orange max zone: the last two steps of the range. */
internal fun maxZoneStart(range: IntRange): Int =
    (range.last - 1).coerceAtLeast(range.first + 1)

/** Orange is the max zone on both ANC and Ambient; blue is the normal range. */
internal fun isMaxZone(level: Int?, range: IntRange): Boolean =
    level != null && level >= maxZoneStart(range)

internal fun levelForArcFraction(fraction: Float, range: IntRange): Int {
    val span = range.last - range.first
    return (range.first + fraction.coerceIn(0f, 1f) * span).roundToInt()
}

internal fun tickZone(index: Int, currentIndex: Int, count: Int): TickZone = when {
    index == currentIndex -> TickZone.CURRENT
    index < currentIndex ->
        if (index >= (count - 2).coerceAtLeast(0)) TickZone.PAST_MAX else TickZone.PAST_NORMAL
    else -> TickZone.FUTURE
}

@DrawableRes
private fun budsIconRes(device: DeviceRecord): Int {
    val label = "${device.modelName.orEmpty()} ${device.name}".lowercase()
    return if (label.contains("buds3") || label.contains("buds 3")) {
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