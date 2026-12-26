package com.ottertondev.onebuds.wear

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ottertondev.onebuds.protocol.BudsPlacement
import com.ottertondev.onebuds.protocol.BudsStatus
import com.ottertondev.onebuds.protocol.EqPreset
import com.ottertondev.onebuds.protocol.NoiseMode
import com.ottertondev.onebuds.transport.BudsLink
import com.ottertondev.onebuds.transport.BudsLinkState
import com.ottertondev.onebuds.transport.LinkBudsCommandSink
import com.ottertondev.onebuds.transport.LinkFailure
import com.ottertondev.onebuds.transport.NoiseControlStatus
import com.ottertondev.onebuds.wear.ui.BudsCapabilities
import com.ottertondev.onebuds.wear.ui.BudsModel
import com.ottertondev.onebuds.wear.ui.ConnectionIntent
import com.ottertondev.onebuds.wear.ui.ConnectionModel
import com.ottertondev.onebuds.wear.ui.ConnectionState
import com.ottertondev.onebuds.wear.ui.DeviceRecord
import com.ottertondev.onebuds.wear.ui.FailureReason
import com.ottertondev.onebuds.wear.ui.OneBudNotice
import com.ottertondev.onebuds.wear.ui.ConfirmedCustomEqLayout
import com.ottertondev.onebuds.wear.ui.placementPresentation
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Owns the connection screen state, persists remembered devices, and reports
 * what the buds link in `:transport` is doing.
 */
class WearViewModel(
    private val store: DeviceStore = InMemoryDeviceStore(),
    private val clock: () -> Long = System::currentTimeMillis,
    private val link: BudsLink? = null,
    linkSource: Flow<BudsLink?>? = null,
    private val connectTimeoutMillis: Long = 15_000L,
    private val log: (String) -> Unit = {},
) : ViewModel() {

    private val _model = MutableStateFlow(loadInitialModel())
    val model: StateFlow<ConnectionModel> = _model.asStateFlow()

    /**
     * The link currently in use. A fixed [link] wins; otherwise this follows
     * [linkSource] so a ViewModel created before the service published its link
     * picks it up instead of staying linkless forever.
     */
    @Volatile
    private var activeLink: BudsLink? = link
    private val pendingControls = mutableListOf<(BudsLink) -> Unit>()
    private var keepControllerVisible = false

    /**
     * True only after the link delivered a status frame during this process.
     * A persisted snapshot or a socket that merely opened does not count.
     */
    @Volatile
    private var liveStatusSeen = false
    private var connectWatchdog: Job? = null
    private var connectAttempt = 0

    init {
        if (link != null) {
            observe(link)
        } else if (linkSource != null) {
            viewModelScope.launch {
                linkSource.collect { published ->
                    if (published != null && published !== activeLink) {
                        activeLink = published
                        observe(published)
                        if (pendingControls.isNotEmpty()) {
                            when (published.state.value) {
                                BudsLinkState.Connected -> flushPendingControls()
                                BudsLinkState.Connecting -> Unit
                                else -> {
                                    val address = _model.value.activeDevice?.address
                                        ?: _model.value.lastUsed?.address
                                    if (address != null) published.connect(address)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun observe(source: BudsLink) {
        viewModelScope.launch {
            source.state.collect { linkState -> applyLinkState(linkState) }
        }
        viewModelScope.launch {
            source.status.collect { status ->
                if (status != null) {
                    val live = source.state.value == BudsLinkState.Connected
                    if (live) markLiveStatus()
                    val incoming = if (live) status else status.copy(
                        leftCharging = null,
                        rightCharging = null,
                        caseCharging = null,
                    )
                    val hadNotice = _model.value.oneBudNotice != null
                    val bothWorn = placementPresentation(incoming).bothWorn
                    _model.update { current ->
                        val merged = current.status?.merge(incoming) ?: incoming
                        val pendingMode = (current.noiseControl as? NoiseControlStatus.Pending)?.mode
                        current.copy(
                            status = if (pendingMode != null) merged.copy(noiseMode = pendingMode) else merged,
                            intent = if (live) ConnectionIntent.Connected else current.intent,
                            oneBudNotice = if (bothWorn) null else current.oneBudNotice,
                        )
                    }
                    if (hadNotice && bothWorn) {
                        log(
                            "[ANC] one-bud notice cleared reason=both-worn " +
                                "placement=${placementLog(status)} at=${clock()}",
                        )
                    }
                    persist()
                }
            }
        }
        viewModelScope.launch {
            source.noiseControl.collect { status ->
                val confirmedMode = (status as? NoiseControlStatus.Confirmed)?.mode
                if (confirmedMode != null) {
                    log(
                        "[ANC] mode=$confirmedMode confirm placement=${placementLog(effectiveStatus())} " +
                            "at=${clock()}",
                    )
                    if (_model.value.oneBudNotice != null) {
                        log("[ANC] one-bud notice cleared reason=confirmed at=${clock()}")
                    }
                }
                _model.update { current ->
                    current.copy(
                        noiseControl = status,
                        status = if (confirmedMode != null) {
                            (current.status ?: BudsStatus()).copy(noiseMode = confirmedMode)
                        } else {
                            current.status
                        },
                        oneBudNotice = if (confirmedMode != null) null else current.oneBudNotice,
                    )
                }
            }
        }
    }

    /**
     * Mirrors the transport's state onto the screen intent. The transport speaks
     * in socket outcomes; this is where they become what the user is told.
     */
    private fun applyLinkState(linkState: BudsLinkState) {
        // The hidden placement previews are static demo states; a link event
        // must not kick them back to the real screen mid-capture.
        if (_model.value.debugStatus != null) return
        clearCharging()
        when (linkState) {
            BudsLinkState.Idle -> {
                stopConnectWatchdog()
                return
            }
            BudsLinkState.Connecting -> {
                armConnectWatchdog()
                if (liveStatusSeen || keepControllerVisible) {
                    _model.update { it.copy(debugPreview = null) }
                } else {
                    _model.update {
                        it.copy(intent = ConnectionIntent.Connecting, debugPreview = null)
                    }
                }
            }
            BudsLinkState.Connected -> {
                keepControllerVisible = false
                if (!liveStatusSeen) {
                    _model.update {
                        it.copy(intent = ConnectionIntent.Connecting, debugPreview = null)
                    }
                    armConnectWatchdog()
                } else {
                    _model.update {
                        it.copy(intent = ConnectionIntent.Connected, debugPreview = null)
                    }
                }
                flushPendingControls()
            }
            is BudsLinkState.Failed -> {
                stopConnectWatchdog()
                if (liveStatusSeen) {
                    _model.update {
                        it.copy(intent = ConnectionIntent.Connected, debugPreview = null)
                    }
                } else {
                    pendingControls.clear()
                    keepControllerVisible = false
                    _model.update {
                        it.copy(
                            intent = ConnectionIntent.Failed(linkState.reason.toFailureReason()),
                            noiseControl = NoiseControlStatus.Idle,
                            debugPreview = null,
                        )
                    }
                }
            }
        }
    }

    /** Charging is live state: any link transition or disconnect clears it. */
    private fun clearCharging() {
        _model.update { current ->
            val status = current.status ?: return@update current
            if (status.leftCharging == null && status.rightCharging == null &&
                status.caseCharging == null
            ) {
                current
            } else {
                current.copy(
                    status = status.copy(
                        leftCharging = null,
                        rightCharging = null,
                        caseCharging = null,
                    ),
                )
            }
        }
    }

    /**
     * Reveals the controller on the first real status frame of the session and
     * remembers that this device has connected successfully.
     */
    private fun markLiveStatus() {
        if (liveStatusSeen) return
        liveStatusSeen = true
        stopConnectWatchdog()
        val active = _model.value.activeDevice
        if (active != null && !active.hasConnected) {
            val updated = active.copy(hasConnected = true)
            _model.update {
                it.copy(
                    devices = it.devices.upsert(updated),
                    activeDevice = updated,
                )
            }
        }
    }

    /**
     * A connect attempt that never produces a live status must not leave the
     * watch spinning. The token keeps an older attempt from failing a newer one.
     */
    private fun armConnectWatchdog() {
        if (connectTimeoutMillis <= 0L) return
        connectWatchdog?.cancel()
        val token = ++connectAttempt
        connectWatchdog = viewModelScope.launch {
            delay(connectTimeoutMillis)
            if (token != connectAttempt || liveStatusSeen || _model.value.debugStatus != null) return@launch
            val current = activeLink
            if (current?.state?.value == BudsLinkState.Connected) {
                current.disconnect()
            }
            pendingControls.clear()
            keepControllerVisible = false
            _model.update {
                it.copy(
                    intent = ConnectionIntent.Failed(FailureReason.CouldNotReachBuds),
                    noiseControl = NoiseControlStatus.Idle,
                    debugPreview = null,
                )
            }
        }
    }

    private fun stopConnectWatchdog() {
        connectAttempt++
        connectWatchdog?.cancel()
        connectWatchdog = null
    }

    private fun flushPendingControls() {
        val link = activeLink ?: return
        val pending = pendingControls.toList()
        pendingControls.clear()
        pending.forEach { it(link) }
    }

    private fun sendOrReconnect(action: (BudsLink) -> Unit) {
        val link = activeLink
        if (link == null) {
            keepControllerVisible = true
            pendingControls += action
            return
        }
        when (link.state.value) {
            BudsLinkState.Connected -> action(link)
            BudsLinkState.Connecting -> {
                keepControllerVisible = true
                pendingControls += action
            }
            else -> {
                keepControllerVisible = true
                pendingControls += action
                val address = _model.value.activeDevice?.address ?: _model.value.lastUsed?.address
                if (address != null) {
                    armConnectWatchdog()
                    link.connect(address)
                }
            }
        }
    }
    private fun LinkFailure.toFailureReason(): FailureReason = when (this) {
        LinkFailure.DeviceNotBonded -> FailureReason.DeviceNoLongerPaired
        LinkFailure.BluetoothOff, LinkFailure.NoAdapter -> FailureReason.BluetoothOff
        LinkFailure.Occupied -> FailureReason.BudsInUse
        LinkFailure.LeaseNotGranted,
        LinkFailure.SocketRefused,
        LinkFailure.SocketClosed,
        LinkFailure.ReadError,
        -> FailureReason.CouldNotReachBuds
    }

    private fun loadInitialModel(): ConnectionModel {
        val saved = store.load()
        val active = saved.activeAddress?.let { addr ->
            saved.devices.firstOrNull { it.address == addr }
        } ?: saved.devices.maxByOrNull { it.lastUsedAtMillis }

        val restoredStatus = saved.lastStatus?.toBudsStatus()
        val restoredEq = saved.eqPresetWire?.let { EqPreset.fromWire(it) }

        return ConnectionModel(
            devices = saved.devices,
            activeDevice = active,
            intent = ConnectionIntent.Idle,
            status = restoredStatus,
            eqPreset = restoredEq,
            customEqBands = ConfirmedCustomEqLayout.normalize(saved.customEqBands),
        )
    }

    private fun StoredBudsState.toBudsStatus(): BudsStatus = BudsStatus(
        leftBattery = leftBattery?.takeIf { it in 0..100 },
        rightBattery = rightBattery?.takeIf { it in 0..100 },
        caseBattery = caseBattery?.takeIf { it in 1..100 },
        noiseMode = noiseMode?.let { NoiseMode.fromWire(it) },
        ancLevel = ancLevel,
        ambientVolume = ambientVolume,
    )

    private fun BudsStatus.toStoredBudsState(): StoredBudsState = StoredBudsState(
        leftBattery = leftBattery?.takeIf { it in 0..100 },
        rightBattery = rightBattery?.takeIf { it in 0..100 },
        caseBattery = caseBattery?.takeIf { it in 1..100 },
        noiseMode = noiseMode?.wire,
        ancLevel = ancLevel,
        ambientVolume = ambientVolume,
    )

    /**
     * Merges currently bonded Galaxy Buds into the remembered list so first-run
     * watches pick up already-paired buds (and watches returning from Bluetooth
     * settings notice newly paired ones) without losing history.
     */
    fun syncPairedDevices(bonded: List<DeviceRecord>) {
        if (bonded.isEmpty()) return
        _model.update { current ->
            var merged = current.devices
            for (record in bonded) {
                val existing = merged.firstOrNull { it.address == record.address }
                val updated = if (existing != null) {
                    existing.copy(
                        name = record.name,
                        modelName = existing.modelName ?: record.modelName,
                    )
                } else {
                    record
                }
                merged = merged.upsert(updated)
            }

            val refreshedActive = current.activeDevice?.let { active ->
                merged.firstOrNull { it.address == active.address } ?: active
            } ?: merged.maxByOrNull { it.lastUsedAtMillis }

            current.copy(
                devices = merged,
                activeDevice = refreshedActive,
            )
        }
        persist()
    }

    fun rememberDevice(record: DeviceRecord) {
        _model.update { current ->
            current.copy(
                devices = current.devices.upsert(record),
                activeDevice = record,
            )
        }
        persist()
    }

    fun openDevicePicker() {
        _model.update { it.copy(pickerOpen = true, debugPreview = null) }
    }

    fun closeDevicePicker() {
        _model.update { it.copy(pickerOpen = false, debugPreview = null) }
    }

    /**
     * Starts a connection attempt for the active device. If [bondedAddresses] is
     * provided and the device is no longer bonded in the OS, fails immediately
     * with [FailureReason.NothingPaired] or [FailureReason.DeviceNoLongerPaired].
     */
    fun connect(bondedAddresses: Set<String>? = null) {
        val current = _model.value
        val target = current.activeDevice ?: current.lastUsed

        if (bondedAddresses != null) {
            when {
                target != null && target.address !in bondedAddresses -> {
                    reportFailure(FailureReason.DeviceNoLongerPaired)
                    return
                }
                target == null && bondedAddresses.isEmpty() -> {
                    reportFailure(FailureReason.NothingPaired)
                    return
                }
            }
        }

        pendingControls.clear()
        keepControllerVisible = false
        val keepController = liveStatusSeen

        val now = clock()
        var targetAddress: String? = null
        _model.update { state ->
            val resolvedTarget = state.activeDevice ?: state.lastUsed
            if (resolvedTarget == null) {
                state.copy(intent = ConnectionIntent.Connecting)
            } else {
                val stamped = resolvedTarget.copy(lastUsedAtMillis = now)
                targetAddress = stamped.address
                state.copy(
                    devices = state.devices.upsert(stamped),
                    activeDevice = stamped,
                    intent = if (keepController) {
                        ConnectionIntent.Connected
                    } else {
                        ConnectionIntent.Connecting
                    },
                )
            }
        }
        persist()

        // Nothing would drive the screen back out of Connecting if the link
        // never reaches us, so say so instead of spinning forever.
        val resolvedLink = activeLink
        if (resolvedLink == null) {
            reportFailure(FailureReason.CouldNotReachBuds)
            return
        }
        val address = targetAddress
        if (address == null) {
            reportFailure(FailureReason.NothingPaired)
            return
        }
        armConnectWatchdog()
        resolvedLink.connect(address)
    }

    fun cancel() {
        val stay = liveStatusSeen
        clearCharging()
        stopConnectWatchdog()
        pendingControls.clear()
        keepControllerVisible = false
        activeLink?.disconnect()
        _model.update {
            it.copy(
                intent = if (stay) ConnectionIntent.Connected else ConnectionIntent.Idle,
                noiseControl = NoiseControlStatus.Idle,
            )
        }
    }

    /** Leave the link open. The link publishes `Idle`, which resets the intent. */
    fun disconnect() {
        val stay = liveStatusSeen
        clearCharging()
        stopConnectWatchdog()
        pendingControls.clear()
        keepControllerVisible = false
        activeLink?.disconnect()
        _model.update {
            it.copy(
                intent = if (stay) ConnectionIntent.Connected else ConnectionIntent.Idle,
                noiseControl = NoiseControlStatus.Idle,
            )
        }
    }

    /**
     * Removes the active device and disconnects. If other saved devices remain,
     * the most recently used one becomes active and the screen falls back to
     * Saved - Disconnected; otherwise it falls back to New - Disconnected.
     */
    fun forgetDevice() {
        val current = _model.value
        val target = current.activeDevice ?: current.lastUsed ?: return
        activeLink?.disconnect()
        stopConnectWatchdog()
        liveStatusSeen = false
        pendingControls.clear()
        keepControllerVisible = false
        val remaining = current.devices.filterNot { it.address == target.address }
        val next = remaining.maxByOrNull { it.lastUsedAtMillis }
        _model.update {
            it.copy(
                devices = remaining,
                activeDevice = next,
                pickerOpen = false,
                intent = ConnectionIntent.Idle,
                status = null,
                noiseControl = NoiseControlStatus.Idle,
                eqPreset = null,
                customEqBands = ConfirmedCustomEqLayout.flat(),
                debugPreview = null,
            )
        }
        persist()
    }

    /**
     * Ask the buds for a noise control mode.
     *
     * The selected pill updates immediately; the transport still confirms the
     * mode in the background. Adaptive is refused when the model lacks it.
     */
    fun setNoiseMode(mode: NoiseMode) {
        if (mode == NoiseMode.ADAPTIVE && currentCapabilities()?.supportsAdaptive == false) return
        val lastSent = activeLink?.lastSentNoiseMode
        val lastRequest = lastNoiseRequestMode()
        if (mode == lastSent || mode == lastRequest) {
            log(
                "[ANC] setNoiseMode mode=$mode deduped lastSent=$lastSent " +
                    "lastRequest=$lastRequest at=${clock()}",
            )
            return
        }
        val placementStatus = effectiveStatus()
        val presentation = placementPresentation(placementStatus)
        log(
            "[ANC] setNoiseMode mode=$mode send placement=${placementLog(placementStatus)} " +
                "oneBudWorn=${presentation.oneBudWorn} at=${clock()}",
        )
        val livePlacement = liveStatusSeen || _model.value.debugStatus != null
        val notice = if (mode != NoiseMode.OFF && presentation.oneBudWorn && livePlacement) {
            log(
                "[ANC] one-bud notice mode=$mode placement=${placementLog(placementStatus)} " +
                    "at=${clock()}",
            )
            OneBudNotice(clock())
        } else {
            null
        }
        _model.update { current ->
            current.copy(
                status = (current.status ?: BudsStatus()).copy(noiseMode = mode),
                noiseControl = NoiseControlStatus.Pending(mode),
                oneBudNotice = notice ?: current.oneBudNotice,
            )
        }
        persist()
        sendOrReconnect { link -> LinkBudsCommandSink(link).setNoiseMode(mode) }
    }

    /**
     * The mode of the last noise request this ViewModel accepted, if any. This
     * is request state, not the optimistic `status.noiseMode` selection.
     */
    private fun lastNoiseRequestMode(): NoiseMode? = when (val status = _model.value.noiseControl) {
        is NoiseControlStatus.Pending -> status.mode
        is NoiseControlStatus.Confirmed -> status.mode
        is NoiseControlStatus.Unconfirmed -> status.mode
        NoiseControlStatus.Idle -> null
    }

    /** Dismiss the transient one-bud notice without waiting for its timer. */
    fun dismissOneBudNotice() {
        _model.update { it.copy(oneBudNotice = null) }
    }

    /**
     * Status used for placement decisions. The hidden preview may substitute a
     * demo status; real behaviour always reads the live merged status.
     */
    private fun effectiveStatus(): BudsStatus? {
        val current = _model.value
        return if (current.debugPreview != null) {
            current.debugStatus ?: current.status
        } else {
            current.status
        }
    }

    private fun placementLog(status: BudsStatus?): String =
        "L:" + (status?.leftPlacement?.name ?: BudsPlacement.UNKNOWN.name) +
            ",R:" + (status?.rightPlacement?.name ?: BudsPlacement.UNKNOWN.name)

    /** Turn conversation detection on or off; ignored when the model lacks it. */
    fun setConversationDetection(enabled: Boolean) {
        if (currentCapabilities()?.supportsConversationDetection == false) return
        _model.update { current ->
            current.copy(
                status = (current.status ?: BudsStatus()).copy(conversationDetection = enabled),
            )
        }
        persist()
        sendOrReconnect { link -> LinkBudsCommandSink(link).setConversationDetection(enabled) }
    }

    /** Noise-cancelling strength, bounded by the connected model. */
    fun setAncLevel(level: Int) {
        val range = currentCapabilities()?.ancLevels ?: return
        val value = level.coerceIn(range)
        _model.update { current ->
            current.copy(status = (current.status ?: BudsStatus()).copy(ancLevel = value))
        }
        persist()
        sendOrReconnect { link -> LinkBudsCommandSink(link).setAncLevel(value) }
    }

    /** Transparency volume, bounded by the connected model. */
    fun setAmbientVolume(level: Int) {
        val range = currentCapabilities()?.ambientLevels ?: return
        val value = level.coerceIn(range)
        _model.update { current ->
            current.copy(status = (current.status ?: BudsStatus()).copy(ambientVolume = value))
        }
        persist()
        sendOrReconnect { link -> LinkBudsCommandSink(link).setAmbientVolume(value) }
    }

    /** Noise control while only one earbud is worn (id 0x6F). */
    fun setOneEarbudNoiseControl(enabled: Boolean) {
        sendOrReconnect { link -> LinkBudsCommandSink(link).setOneEarbudNoiseControl(enabled) }
    }

    /** Ambient sound / sidetone during calls (id 0x8B). */
    fun setAmbientDuringCalls(enabled: Boolean) {
        sendOrReconnect { link -> LinkBudsCommandSink(link).setAmbientDuringCalls(enabled) }
    }

    /** In-ear detection for calls (id 0x6E). */
    fun setInEarDetectionForCalls(enabled: Boolean) {
        sendOrReconnect { link -> LinkBudsCommandSink(link).setInEarDetectionForCalls(enabled) }
    }


    /**
     * Send a preset. Fire-and-forget: `0x61` does not report EQ back, so this
     * updates the local selection only and never claims confirmation.
     */
    fun setEqPreset(preset: EqPreset) {
        val capabilities = currentCapabilities() ?: return
        if (!capabilities.supportsEqPresets) return
        if (preset == EqPreset.CUSTOM && capabilities.customEqEditor == null) return
        _model.update { it.copy(eqPreset = preset) }
        persist()
        if (preset == EqPreset.CUSTOM) {
            val bands = _model.value.customEqBands
            sendOrReconnect { link ->
                val sink = LinkBudsCommandSink(link)
                sink.setCustomEq(bands)
                sink.setEqPreset(EqPreset.CUSTOM)
            }
        } else {
            sendOrReconnect { link -> LinkBudsCommandSink(link).setEqPreset(preset) }
        }
    }

    /**
     * Save the custom EQ table as the custom preset (wire byte 7). Bands are
     * clamped to the confirmed layout, applied locally at once and sent
     * fire-and-forget like the other EQ controls.
     */
    fun setCustomEqBands(bands: List<Int>) {
        if (currentCapabilities()?.customEqEditor == null) return
        val normalized = ConfirmedCustomEqLayout.normalize(bands)
        val current = _model.value
        if (normalized == current.customEqBands && current.eqPreset == EqPreset.CUSTOM) return
        _model.update {
            it.copy(
                customEqBands = normalized,
                eqPreset = EqPreset.CUSTOM,
            )
        }
        persist()
        sendOrReconnect { link ->
            val sink = LinkBudsCommandSink(link)
            sink.setCustomEq(normalized)
            sink.setEqPreset(EqPreset.CUSTOM)
        }
    }

    private fun currentCapabilities(): BudsCapabilities? {
        val record = _model.value.activeDevice ?: _model.value.lastUsed ?: return null
        return BudsModel.from(record).capabilities
    }

    /**
     * Hidden debug affordance: each tap of the clock area advances to the next
     * screen, starting from whatever is showing right now, so the first tap
     * always changes something. After the last screen it clears the override and
     * returns to the real model.
     */
    fun cycleDebugPreview() {
        val sample = _model.value.activeDevice
            ?: _model.value.lastUsed
            ?: DeviceRecord(address = "00:00:00:00:00:00", name = "Kirati's Buds3 FE")

        _model.update { current ->
            if (current.debugPreview is ConnectionState.Connected) {
                val demo = nextPlacementDemo(current.debugStatus)
                return@update if (demo == null) {
                    current.copy(debugPreview = null, debugStatus = null)
                } else {
                    current.copy(
                        debugPreview = ConnectionState.Connected(sample),
                        debugStatus = demo,
                    )
                }
            }
            val shown = current.toScreenState()
            val next = when (shown) {
                is ConnectionState.NewDisconnected -> ConnectionState.SavedDisconnected(sample)
                is ConnectionState.SavedDisconnected -> ConnectionState.SavedConnecting(sample)
                is ConnectionState.SavedConnecting ->
                    ConnectionState.SavedFailed(sample, FailureReason.CouldNotReachBuds)
                is ConnectionState.SavedFailed -> ConnectionState.ChangeDevice(listOf(sample), sample)
                is ConnectionState.ChangeDevice -> ConnectionState.ChangeDeviceConnecting(listOf(sample), sample)
                is ConnectionState.ChangeDeviceConnecting -> ConnectionState.Connected(sample)
                is ConnectionState.Connected -> null
            }
            current.copy(debugPreview = next, debugStatus = null)
        }
    }

    /**
     * Placement demo statuses for the hidden preview cycler, in screenshot
     * order: one bud worn, open case, closed case hidden, both closed asleep,
     * charging true (right + case), charging false.
     */
    private fun nextPlacementDemo(current: BudsStatus?): BudsStatus? = when {
        current == null -> BudsStatus(
            leftBattery = 57,
            rightBattery = 22,
            caseBattery = 86,
            leftPlacement = BudsPlacement.WEARING,
            rightPlacement = BudsPlacement.IDLE,
            noiseMode = NoiseMode.OFF,
        )
        current.leftPlacement == BudsPlacement.WEARING -> BudsStatus(
            leftBattery = 57,
            rightBattery = 22,
            caseBattery = 86,
            leftPlacement = BudsPlacement.CASE,
            rightPlacement = BudsPlacement.IDLE,
            noiseMode = NoiseMode.OFF,
        )
        current.leftPlacement == BudsPlacement.CASE &&
            current.rightPlacement == BudsPlacement.IDLE -> BudsStatus(
            leftBattery = 57,
            rightBattery = 22,
            caseBattery = 86,
            leftPlacement = BudsPlacement.CLOSED_CASE,
            rightPlacement = BudsPlacement.IDLE,
            noiseMode = NoiseMode.OFF,
        )
        current.leftPlacement == BudsPlacement.CLOSED_CASE &&
            current.rightPlacement != BudsPlacement.CLOSED_CASE -> BudsStatus(
            leftBattery = 57,
            rightBattery = 22,
            caseBattery = 86,
            leftPlacement = BudsPlacement.CLOSED_CASE,
            rightPlacement = BudsPlacement.CLOSED_CASE,
            noiseMode = NoiseMode.OFF,
        )
        current.leftPlacement == BudsPlacement.CLOSED_CASE &&
            current.rightPlacement == BudsPlacement.CLOSED_CASE -> BudsStatus(
            leftBattery = 57,
            rightBattery = 22,
            caseBattery = 86,
            leftPlacement = BudsPlacement.CASE,
            rightPlacement = BudsPlacement.CASE,
            leftCharging = false,
            rightCharging = true,
            caseCharging = true,
            noiseMode = NoiseMode.OFF,
        )
        current.leftPlacement == BudsPlacement.CASE &&
            current.rightPlacement == BudsPlacement.CASE &&
            current.rightCharging == true -> BudsStatus(
            leftBattery = 57,
            rightBattery = 22,
            caseBattery = 86,
            leftPlacement = BudsPlacement.CASE,
            rightPlacement = BudsPlacement.CASE,
            leftCharging = false,
            rightCharging = false,
            caseCharging = false,
            noiseMode = NoiseMode.OFF,
        )
        else -> null
    }

    fun reportFailure(reason: FailureReason) {
        clearCharging()
        if (liveStatusSeen) {
            _model.update { it.copy(intent = ConnectionIntent.Connected, debugPreview = null) }
        } else {
            stopConnectWatchdog()
            pendingControls.clear()
            keepControllerVisible = false
            _model.update {
                it.copy(intent = ConnectionIntent.Failed(reason), debugPreview = null)
            }
        }
    }

    fun selectDevice(record: DeviceRecord) {
        val stamped = record.copy(lastUsedAtMillis = clock())
        val switchingDevice = _model.value.activeDevice?.address != stamped.address
        if (switchingDevice) liveStatusSeen = false
        _model.update {
            it.copy(
                devices = it.devices.upsert(stamped),
                activeDevice = stamped,
                pickerOpen = false,
                debugPreview = null,
                status = if (switchingDevice) null else it.status,
                eqPreset = if (switchingDevice) null else it.eqPreset,
                customEqBands = if (switchingDevice) ConfirmedCustomEqLayout.flat() else it.customEqBands,
                intent = if (!switchingDevice && liveStatusSeen) {
                    it.intent
                } else {
                    ConnectionIntent.Connecting
                },
            )
        }
        persist()
        // Picking a device must actually open the link, not just change the screen.
        armConnectWatchdog()
        activeLink?.connect(stamped.address)
    }

    private fun persist() {
        val state = _model.value
        store.save(
            StoredDevices(
                devices = state.devices,
                activeAddress = state.activeDevice?.address,
                lastStatus = state.status?.toStoredBudsState(),
                eqPresetWire = state.eqPreset?.wire,
                customEqBands = state.customEqBands,
            ),
        )
    }

    private fun List<DeviceRecord>.upsert(record: DeviceRecord): List<DeviceRecord> {
        val index = indexOfFirst { it.address == record.address }
        return if (index >= 0) {
            toMutableList().also { it[index] = record }
        } else {
            this + record
        }
    }

    companion object {
        fun factory(
            context: Context,
            link: BudsLink? = null,
            linkSource: Flow<BudsLink?>? = null,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    WearViewModel(
                        store = SharedPreferencesDeviceStore(context),
                        link = link,
                        linkSource = linkSource,
                        log = { message -> android.util.Log.d("OneBudsAnc", message) },
                    ) as T
            }

        fun bluetoothSettingsIntent(context: Context): Intent =
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        @SuppressLint("MissingPermission")
        fun hasNearbyPermission(context: Context): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.BLUETOOTH_CONNECT,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }

        fun hasBluetoothAdapter(context: Context): Boolean =
            runCatching {
                context.getSystemService(BluetoothManager::class.java)?.adapter != null
            }.getOrDefault(false)

        @SuppressLint("MissingPermission")
        fun isBluetoothEnabled(context: Context): Boolean =
            runCatching {
                context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
            }.getOrDefault(false)

        /**
         * Which failure to report before even attempting a connection, if any.
         * Returns null when it is worth trying.
         */
        fun preconditionFailure(context: Context): FailureReason? = when {
            !hasBluetoothAdapter(context) -> FailureReason.NothingPaired
            !isBluetoothEnabled(context) -> FailureReason.BluetoothOff
            !hasNearbyPermission(context) -> FailureReason.PermissionMissing
            else -> null
        }

        @SuppressLint("MissingPermission")
        fun pairedDevices(context: Context): List<DeviceRecord> {
            if (!hasNearbyPermission(context)) return emptyList()
            val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
            return runCatching {
                adapter.bondedDevices
                    .orEmpty()
                    .filter { isLikelyBuds(it.name) }
                    .map { DeviceRecord(address = it.address, name = it.name ?: "Galaxy Buds") }
            }.getOrDefault(emptyList())
        }

        /** Buds are the only thing this app manages, so the picker stays honest. */
        private fun isLikelyBuds(name: String?): Boolean {
            val n = name ?: return false
            return n.contains("buds", ignoreCase = true) ||
                n.contains("galaxy buds", ignoreCase = true)
        }
    }
}
