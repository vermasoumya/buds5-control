package com.neckband.buds5control.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.Build
import com.neckband.buds5control.protocol.AncStrength
import com.neckband.buds5control.protocol.AncTopMode
import com.neckband.buds5control.protocol.ButtonFunction
import com.neckband.buds5control.protocol.ButtonPressAction
import com.neckband.buds5control.protocol.DualDeviceEntry
import com.neckband.buds5control.protocol.DynamicBands
import com.neckband.buds5control.protocol.EqPreset
import com.neckband.buds5control.protocol.GestureEntry
import com.neckband.buds5control.protocol.OpoFrame
import com.neckband.buds5control.protocol.OpoPacket
import com.neckband.buds5control.protocol.OpoStreamFramer
import com.neckband.buds5control.protocol.Wireless5Protocol
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap

enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    INITIALIZING,
    CONNECTED
}

data class PairedDeviceSummary(
    val name: String,
    val address: String,
    val isLikelyWireless5Anc: Boolean
)

data class NeckbandUiState(
    val status: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val statusMessage: String = "Ready to connect",
    val errorBanner: String? = null,
    val deviceName: String = "realme Buds Wireless 5 ANC",
    val deviceAddress: String? = null,
    val pairedDevices: List<PairedDeviceSummary> = emptyList(),
    val productId: String? = null,
    val firmwareVersion: String? = null,
    val protocolVersion: String? = null,
    val activeCodec: String? = null,
    val bitmapHex: String? = null,
    val batteryPercent: Int? = null,
    val isCharging: Boolean = false,
    val ancTopMode: AncTopMode? = null,
    val ancStrength: AncStrength = AncStrength.MEDIUM,
    val smartDetectedStrength: AncStrength? = null,
    val ancCycleMask: Int = 0x0A,
    val windNoiseReduction: Boolean = false,
    val eqPreset: EqPreset? = null,
    val dynamicAudioEnabled: Boolean = false,
    val dynamicBands: DynamicBands = DynamicBands(),
    val hasDynamicBandsSupport: Boolean = true,
    val spatialAudio: Boolean = false,
    val vocalEnhancement: Boolean = false,
    val gameMode: Boolean = false,
    val autoAnswerCalls: Boolean = false,
    val findPhoneEnabled: Boolean = false,
    val dualConnectionEnabled: Boolean = false,
    val dualDevices: List<DualDeviceEntry> = emptyList(),
    val gestures: List<GestureEntry> = emptyList(),
    val findingNeckband: Boolean = false,
    val packetLog: List<String> = emptyList()
)

@SuppressLint("MissingPermission")
class NeckbandController(
    private val context: Context,
    private val ringer: PhoneRinger
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()

    private val _state = MutableStateFlow(NeckbandUiState())
    val state: StateFlow<NeckbandUiState> = _state

    private var socket: BluetoothSocket? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null
    private var readerJob: Job? = null
    private var connectJob: Job? = null

    private var seqCounter = 0x10
    private val pendingReplies = ConcurrentHashMap<Long, CompletableDeferred<OpoPacket>>()
    private var commandBitmap: Set<Int> = emptySet()

    private val prefs = context.getSharedPreferences("buds5_prefs", Context.MODE_PRIVATE)

    init {
        val lastAddr = prefs.getString("last_address", null)
        if (lastAddr != null) {
            _state.update { it.copy(deviceAddress = lastAddr) }
        }
    }

    private fun bluetoothAdapter(): BluetoothAdapter? {
        val mgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return mgr?.adapter
    }

    fun refreshPairedDevices() {
        val adapter = bluetoothAdapter() ?: return
        val bonded = runCatching { adapter.bondedDevices }.getOrNull().orEmpty()
        val list = bonded.map { dev ->
            val name = runCatching { dev.name }.getOrNull().orEmpty().ifBlank { "Bluetooth Device" }
            PairedDeviceSummary(
                name = name,
                address = dev.address,
                isLikelyWireless5Anc = name.contains("Wireless 5", ignoreCase = true) ||
                    name.contains("realme", ignoreCase = true)
            )
        }.sortedByDescending { it.isLikelyWireless5Anc }
        _state.update { it.copy(pairedDevices = list) }
    }

    fun autoConnectIfPaired() {
        refreshPairedDevices()
        val lastAddr = prefs.getString("last_address", null)
        val devices = _state.value.pairedDevices
        val target = devices.firstOrNull { it.address == lastAddr }
            ?: devices.firstOrNull { it.isLikelyWireless5Anc }
        if (target != null && _state.value.status == ConnectionStatus.DISCONNECTED) {
            connect(target.address)
        }
    }

    fun connect(address: String) {
        connectJob?.cancel()
        connectJob = scope.launch {
            disconnectInternal(updateUi = false)
            val adapter = bluetoothAdapter()
            if (adapter == null || !adapter.isEnabled) {
                _state.update {
                    it.copy(
                        status = ConnectionStatus.DISCONNECTED,
                        statusMessage = "Bluetooth is turned off",
                        errorBanner = "Turn on Bluetooth and try again."
                    )
                }
                return@launch
            }

            val device = runCatching { adapter.getRemoteDevice(address) }.getOrNull()
            if (device == null) {
                _state.update {
                    it.copy(
                        status = ConnectionStatus.DISCONNECTED,
                        errorBanner = "Paired device not found ($address)."
                    )
                }
                return@launch
            }

            val displayName = runCatching { device.name }.getOrNull() ?: "realme Buds Wireless 5 ANC"
            _state.update {
                it.copy(
                    status = ConnectionStatus.CONNECTING,
                    statusMessage = "Connecting to $displayName...",
                    errorBanner = null,
                    deviceName = displayName,
                    deviceAddress = address
                )
            }

            val connectedSocket = openRfcommSocket(device)
            if (connectedSocket == null) {
                _state.update {
                    it.copy(
                        status = ConnectionStatus.DISCONNECTED,
                        statusMessage = "Could not open control link",
                        errorBanner = "Make sure the neckband is powered on, connected, and realme Link is closed."
                    )
                }
                return@launch
            }

            prefs.edit().putString("last_address", address).apply()
            socket = connectedSocket
            inputStream = connectedSocket.inputStream
            outputStream = connectedSocket.outputStream

            _state.update {
                it.copy(
                    status = ConnectionStatus.INITIALIZING,
                    statusMessage = "Reading neckband state..."
                )
            }

            readerJob = scope.launch { readLoop(connectedSocket.inputStream) }
            initializeSession()
        }
    }

    fun disconnect() {
        connectJob?.cancel()
        scope.launch {
            disconnectInternal(updateUi = true)
        }
    }

    fun clearError() {
        _state.update { it.copy(errorBanner = null) }
    }

    private fun openRfcommSocket(device: BluetoothDevice): BluetoothSocket? {
        val adapter = bluetoothAdapter()
        runCatching { adapter?.cancelDiscovery() }
        val uuids = listOf(
            Wireless5Protocol.SERVICE_UUID_OPO_PRIMARY,
            Wireless5Protocol.SERVICE_UUID_OPO_ALT,
            Wireless5Protocol.SERVICE_UUID_SPP
        )
        for (uuid in uuids) {
            for (secure in listOf(true, false)) {
                var candidate: BluetoothSocket? = null
                try {
                    candidate = if (secure) {
                        device.createRfcommSocketToServiceRecord(uuid)
                    } else {
                        device.createInsecureRfcommSocketToServiceRecord(uuid)
                    }
                    candidate.connect()
                    logLine("NOTE: RFCOMM connected via $uuid (secure=$secure)")
                    return candidate
                } catch (_: Exception) {
                    runCatching { candidate?.close() }
                }
            }
        }
        // Reflection fallback on channel 15 if SDP cache on phone is stale
        return try {
            val m = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
            val candidate = m.invoke(device, 15) as BluetoothSocket
            candidate.connect()
            logLine("NOTE: RFCOMM connected via reflection channel 15")
            candidate
        } catch (_: Exception) {
            null
        }
    }

    private fun disconnectInternal(updateUi: Boolean) {
        readerJob?.cancel()
        readerJob = null
        pendingReplies.values.forEach { it.cancel() }
        pendingReplies.clear()
        runCatching { inputStream?.close() }
        runCatching { outputStream?.close() }
        runCatching { socket?.close() }
        inputStream = null
        outputStream = null
        socket = null
        if (updateUi) {
            _state.update {
                it.copy(
                    status = ConnectionStatus.DISCONNECTED,
                    statusMessage = "Disconnected",
                    findingNeckband = false
                )
            }
        }
    }

    private suspend fun readLoop(stream: InputStream) {
        val buffer = ByteArray(1024)
        val framer = OpoStreamFramer()
        try {
            while (true) {
                val n = stream.read(buffer)
                if (n <= 0) break
                val packets = framer.feed(buffer, n)
                for (pkt in packets) {
                    handleIncomingPacket(pkt)
                }
            }
        } catch (_: IOException) {
        } finally {
            disconnectInternal(updateUi = true)
        }
    }

    private suspend fun handleIncomingPacket(pkt: OpoPacket) {
        logLine("RX cmd=0x%04X seq=0x%02X [%s]".format(pkt.cmd, pkt.seq, OpoFrame.toHex(pkt.payload)))

        // Handle buds-initiated requests immediately so firmware does not reset link
        when (pkt.cmd) {
            Wireless5Protocol.CMD_REQ_TIME -> {
                val unix = (System.currentTimeMillis() / 1000L).toInt()
                val ans = byteArrayOf(
                    0x00,
                    (unix and 0xFF).toByte(),
                    ((unix ushr 8) and 0xFF).toByte(),
                    ((unix ushr 16) and 0xFF).toByte(),
                    ((unix ushr 24) and 0xFF).toByte()
                )
                sendReplyRaw(0x8500, pkt.seq, ans)
                return
            }
            Wireless5Protocol.CMD_REQ_APP_CHECK -> {
                sendReplyRaw(0x850C, pkt.seq, byteArrayOf(0x00, 0x01, 0x00))
                return
            }
            Wireless5Protocol.CMD_REQ_HOST_CAPS -> {
                sendReplyRaw(0x851C, pkt.seq, byteArrayOf(0x00, 0x00, 0x00))
                return
            }
            Wireless5Protocol.CMD_REQ_SPATIAL_MODE -> {
                sendReplyRaw(0x851D, pkt.seq, byteArrayOf(0x01))
                return
            }
            Wireless5Protocol.CMD_REQ_FIND_PHONE -> {
                if (pkt.payload.isNotEmpty()) {
                    when (pkt.payload[0].toInt() and 0xFF) {
                        0x05 -> ringer.startRinging()
                        0x06 -> ringer.stopRinging()
                    }
                }
                return
            }
            Wireless5Protocol.CMD_REQ_CAMERA_STATE -> return
        }

        // Complete pending request if matching reply bit (0x8000)
        if ((pkt.cmd and 0x8000) != 0) {
            val baseCmd = pkt.cmd and 0x7FFF
            val key = replyKey(baseCmd, pkt.seq)
            pendingReplies.remove(key)?.complete(pkt)
        }

        // Handle asynchronous pushes from neckband
        when (pkt.cmd) {
            Wireless5Protocol.CMD_EVENT_PUSH -> handleEventPush(pkt.seq, pkt.payload)
            Wireless5Protocol.CMD_PUSH_FEATURE -> {
                val pairs = Wireless5Protocol.parseFeaturePairs(pkt.payload, hasStatusByte = false)
                if (pairs.isNotEmpty()) applyFeatureMap(pairs)
            }
            Wireless5Protocol.CMD_PUSH_EQ -> {
                if (pkt.payload.isNotEmpty()) {
                    val slot = pkt.payload[0].toInt() and 0xFF
                    EqPreset.entries.firstOrNull { it.slot == slot }?.let { preset ->
                        _state.update { it.copy(eqPreset = preset) }
                    }
                }
            }
            Wireless5Protocol.CMD_PUSH_BASS_BAND -> {
                if (pkt.payload.size >= 4) {
                    val level = pkt.payload[2].toInt().coerceIn(-5, 5)
                    val band = pkt.payload[3].toInt() and 0xFF
                    _state.update { st ->
                        val cur = st.dynamicBands
                        val updated = when (band) {
                            1 -> cur.copy(low = level)
                            2 -> cur.copy(mid = level)
                            3 -> cur.copy(high = level)
                            else -> cur
                        }
                        st.copy(dynamicBands = updated)
                    }
                }
            }
        }
    }

    private suspend fun handleEventPush(seq: Int, payload: ByteArray) {
        if (payload.isEmpty()) return
        val code = payload[0].toInt() and 0xFF
        val body = payload.copyOfRange(1, payload.size)
        when (code) {
            Wireless5Protocol.EVENT_BATTERY -> {
                Wireless5Protocol.parseBattery(body, isPush = true)?.let { (lvl, chg) ->
                    _state.update { it.copy(batteryPercent = lvl, isCharging = chg) }
                }
            }
            Wireless5Protocol.EVENT_ANC -> {
                if (body.size >= 3 && body[0].toInt() == 0x01 && body[1].toInt() == 0x01) {
                    Wireless5Protocol.parseAncMaskLe(body, 2)?.let { mask ->
                        val (top, strength) = Wireless5Protocol.decodeAncFromMask(mask)
                        _state.update {
                            it.copy(
                                ancTopMode = top,
                                ancStrength = strength ?: it.ancStrength
                            )
                        }
                    }
                } else if (body.size >= 3 && body[0].toInt() == 0x02) {
                    Wireless5Protocol.parseAncMaskLe(body, 2)?.let { mask ->
                        _state.update { it.copy(ancCycleMask = mask) }
                    }
                } else if (body.size >= 3 && body[0].toInt() == 0x04 && body[1].toInt() == 0x01) {
                    Wireless5Protocol.parseAncMaskLe(body, 2)?.let { mask ->
                        val (_, strength) = Wireless5Protocol.decodeAncFromMask(mask)
                        _state.update { it.copy(smartDetectedStrength = strength) }
                    }
                }
            }
            Wireless5Protocol.EVENT_GAME_MODE -> {
                if (body.isNotEmpty()) {
                    val on = (body.last().toInt() and 0xFF) != 0
                    _state.update { it.copy(gameMode = on) }
                }
            }
            Wireless5Protocol.EVENT_DUAL_DEVICES -> {
                Wireless5Protocol.parseDualDevices(body, isPush = true)?.let { list ->
                    _state.update { it.copy(dualDevices = list) }
                }
            }
            Wireless5Protocol.EVENT_CONN_INFO -> {
                sendReplyRaw(0x8204, seq, byteArrayOf(0x00, 0xF2.toByte()))
            }
            Wireless5Protocol.EVENT_DIAG_JSON -> {
                sendReplyRaw(0x8204, seq, byteArrayOf(0x00, 0xF4.toByte()))
            }
        }
    }

    private suspend fun initializeSession() {
        delay(250)
        // 1. Handshake bitmap
        sendAndAwait(Wireless5Protocol.CMD_HANDSHAKE, seqOverride = 0x01)?.let { pkt ->
            commandBitmap = Wireless5Protocol.parseBitmap(pkt.payload)
            val hex = OpoFrame.toHex(pkt.payload)
            _state.update {
                it.copy(
                    bitmapHex = hex,
                    hasDynamicBandsSupport = Wireless5Protocol.hasDynamicSoundBitmap(commandBitmap)
                )
            }
        } ?: run {
            _state.update {
                it.copy(
                    status = ConnectionStatus.DISCONNECTED,
                    statusMessage = "Handshake timeout",
                    errorBanner = "Neckband did not answer the OPOv1 handshake."
                )
            }
            return
        }

        // 2. Product ID
        sendAndAwait(Wireless5Protocol.CMD_PRODUCT_ID, seqOverride = 0x00)?.let { pkt ->
            val pid = Wireless5Protocol.parseProductId(pkt.payload)
            _state.update { it.copy(productId = pid) }
        }

        // 3. Offered broadcast event codes + subscribe
        val offered = sendAndAwait(Wireless5Protocol.CMD_EVENTS_OFFERED, seqOverride = 0x00)
            ?.let { Wireless5Protocol.parseOfferedEvents(it.payload) }
            ?: listOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x0D, 0xF1, 0xF4)

        val wanted = offered.filter { it in setOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x0D, 0xF1, 0xF4) }
        if (wanted.isNotEmpty()) {
            val subPayload = ByteArray(1 + wanted.size)
            subPayload[0] = wanted.size.toByte()
            wanted.forEachIndexed { idx, c -> subPayload[1 + idx] = c.toByte() }
            sendAndAwait(Wireless5Protocol.CMD_EVENTS_SUBSCRIBE, subPayload, seqOverride = 0x00)
        }

        // 4. Hydrate every real device state sequentially
        refreshAllStateInternal()

        _state.update {
            it.copy(
                status = ConnectionStatus.CONNECTED,
                statusMessage = "Connected (Direct Local RFCOMM)"
            )
        }
    }

    fun refreshAllState() {
        scope.launch {
            if (_state.value.status == ConnectionStatus.CONNECTED) {
                refreshAllStateInternal()
            }
        }
    }

    private suspend fun refreshAllStateInternal() {
        sendAndAwait(Wireless5Protocol.CMD_FIRMWARE, seqOverride = 0x00)?.let { pkt ->
            Wireless5Protocol.parseFirmware(pkt.payload)?.let { fw ->
                _state.update { it.copy(firmwareVersion = fw) }
            }
        }
        sendAndAwait(Wireless5Protocol.CMD_PROTOCOL_VERSION, seqOverride = 0x00)?.let { pkt ->
            if (pkt.payload.size > 1) {
                val ver = pkt.payload.copyOfRange(1, pkt.payload.size).toString(Charsets.UTF_8).trim()
                _state.update { it.copy(protocolVersion = ver) }
            }
        }
        sendAndAwait(Wireless5Protocol.CMD_BATTERY, seqOverride = 0xF0)?.let { pkt ->
            Wireless5Protocol.parseBattery(pkt.payload, isPush = false)?.let { (lvl, chg) ->
                _state.update { it.copy(batteryPercent = lvl, isCharging = chg) }
            }
        }
        readAncState()
        readAncCycleMask()
        readFeatures()
        readEqState()
        if (_state.value.hasDynamicBandsSupport) {
            readDynamicBands()
        }
        readGestures()
        readDualDevices()
        sendAndAwait(Wireless5Protocol.CMD_CODEC_GET, seqOverride = 0x00)?.let { pkt ->
            if (pkt.payload.size >= 2 && (pkt.payload[0].toInt() and 0xFF) == 0) {
                val codec = Wireless5Protocol.codecName(pkt.payload[1].toInt() and 0xFF)
                _state.update { it.copy(activeCodec = codec) }
            }
        }
    }

    private suspend fun readAncState() {
        sendAndAwait(Wireless5Protocol.CMD_ANC_GET, byteArrayOf(0x01, 0x01))?.let { pkt ->
            if (pkt.payload.size >= 4 && (pkt.payload[0].toInt() and 0xFF) == 0) {
                Wireless5Protocol.parseAncMaskLe(pkt.payload, 3)?.let { mask ->
                    val (top, strength) = Wireless5Protocol.decodeAncFromMask(mask)
                    _state.update {
                        it.copy(
                            ancTopMode = top,
                            ancStrength = strength ?: it.ancStrength
                        )
                    }
                    if (strength == AncStrength.SMART) {
                        sendAndAwait(Wireless5Protocol.CMD_ANC_GET, byteArrayOf(0x04, 0x01))?.let { sp ->
                            if (sp.payload.size >= 4 && (sp.payload[0].toInt() and 0xFF) == 0) {
                                Wireless5Protocol.parseAncMaskLe(sp.payload, 3)?.let { sm ->
                                    val (_, s) = Wireless5Protocol.decodeAncFromMask(sm)
                                    _state.update { st -> st.copy(smartDetectedStrength = s) }
                                }
                            }
                        }
                    } else {
                        _state.update { it.copy(smartDetectedStrength = null) }
                    }
                }
            }
        }
    }

    private suspend fun readAncCycleMask() {
        sendAndAwait(Wireless5Protocol.CMD_ANC_GET, byteArrayOf(0x02, 0x01))?.let { pkt ->
            if (pkt.payload.size >= 4 && (pkt.payload[0].toInt() and 0xFF) == 0) {
                Wireless5Protocol.parseAncMaskLe(pkt.payload, 3)?.let { mask ->
                    _state.update { it.copy(ancCycleMask = mask) }
                }
            }
        }
    }

    private suspend fun readFeatures() {
        sendAndAwait(Wireless5Protocol.CMD_FEATURES_GET, Wireless5Protocol.buildFeaturesQuery())?.let { pkt ->
            val pairs = Wireless5Protocol.parseFeaturePairs(pkt.payload, hasStatusByte = true)
            if (pairs.isNotEmpty()) applyFeatureMap(pairs)
        }
    }

    private fun applyFeatureMap(pairs: Map<Int, Boolean>) {
        _state.update { st ->
            st.copy(
                gameMode = pairs[Wireless5Protocol.FEATURE_GAME_MODE] ?: st.gameMode,
                autoAnswerCalls = pairs[Wireless5Protocol.FEATURE_AUTO_ANSWER] ?: st.autoAnswerCalls,
                vocalEnhancement = pairs[Wireless5Protocol.FEATURE_VOCAL_ENHANCE] ?: st.vocalEnhancement,
                dualConnectionEnabled = pairs[Wireless5Protocol.FEATURE_DUAL_DEVICE] ?: st.dualConnectionEnabled,
                windNoiseReduction = pairs[Wireless5Protocol.FEATURE_WIND_NOISE] ?: st.windNoiseReduction,
                spatialAudio = pairs[Wireless5Protocol.FEATURE_SPATIAL_AUDIO] ?: st.spatialAudio,
                dynamicAudioEnabled = pairs[Wireless5Protocol.FEATURE_DYNAMIC_AUDIO] ?: st.dynamicAudioEnabled,
                findPhoneEnabled = pairs[Wireless5Protocol.FEATURE_FIND_PHONE] ?: st.findPhoneEnabled
            )
        }
    }

    private suspend fun readEqState() {
        sendAndAwait(Wireless5Protocol.CMD_EQ_GET)?.let { pkt ->
            if (pkt.payload.size >= 2 && (pkt.payload[0].toInt() and 0xFF) == 0) {
                val slot = pkt.payload[1].toInt() and 0xFF
                val preset = EqPreset.entries.firstOrNull { it.slot == slot }
                _state.update { it.copy(eqPreset = preset) }
            }
        }
    }

    private suspend fun readDynamicBands() {
        sendAndAwait(Wireless5Protocol.CMD_DYNAMIC_BANDS_GET)?.let { pkt ->
            Wireless5Protocol.parseDynamicBands(pkt.payload)?.let { bands ->
                _state.update { it.copy(dynamicBands = bands) }
            }
        }
    }

    private suspend fun readGestures() {
        sendAndAwait(Wireless5Protocol.CMD_GESTURES_GET)?.let { pkt ->
            Wireless5Protocol.parseGestures(pkt.payload)?.let { list ->
                _state.update { it.copy(gestures = list) }
            }
        }
    }

    private suspend fun readDualDevices() {
        sendAndAwait(Wireless5Protocol.CMD_DUAL_GET)?.let { pkt ->
            Wireless5Protocol.parseDualDevices(pkt.payload, isPush = false)?.let { list ->
                _state.update { it.copy(dualDevices = list) }
            }
        }
    }

    // ---- User Actions (All Verified Against Hardware Read-Back) ----

    fun setAncTopMode(mode: AncTopMode) {
        scope.launch {
            val targetBit = when (mode) {
                AncTopMode.OFF -> AncTopMode.OFF.bit
                AncTopMode.TRANSPARENCY -> AncTopMode.TRANSPARENCY.bit
                AncTopMode.ANC -> _state.value.ancStrength.bit
            }
            val reply = sendAndAwait(Wireless5Protocol.CMD_ANC_SET, Wireless5Protocol.buildAncSetPayload(targetBit))
            val status = reply?.payload?.firstOrNull()?.toInt()?.and(0xFF)
            if (status == 0x0E) {
                _state.update { it.copy(errorBanner = "Wear the neckband earbuds to switch noise control.") }
            }
            delay(150)
            readAncState()
        }
    }

    fun setAncStrength(strength: AncStrength) {
        scope.launch {
            val reply = sendAndAwait(Wireless5Protocol.CMD_ANC_SET, Wireless5Protocol.buildAncSetPayload(strength.bit))
            val status = reply?.payload?.firstOrNull()?.toInt()?.and(0xFF)
            if (status == 0x0E) {
                _state.update { it.copy(errorBanner = "Wear the neckband earbuds to switch ANC strength.") }
            }
            delay(150)
            readAncState()
        }
    }

    fun toggleAncCycleMode(mode: AncTopMode) {
        scope.launch {
            val bitMask = 1 shl mode.bit
            val current = _state.value.ancCycleMask
            val next = current xor bitMask
            // Require at least 1 mode in the Noise button cycle
            if ((next and ((1 shl AncTopMode.OFF.bit) or (1 shl AncTopMode.TRANSPARENCY.bit) or (1 shl AncTopMode.ANC.bit))) == 0) {
                _state.update { it.copy(errorBanner = "Keep at least one mode in the Noise button cycle.") }
                return@launch
            }
            sendAndAwait(Wireless5Protocol.CMD_ANC_SET, Wireless5Protocol.buildAncHoldCyclePayload(next))
            delay(120)
            readAncCycleMask()
        }
    }

    fun setFeatureSwitch(featureId: Int, enabled: Boolean) {
        scope.launch {
            val v: Byte = if (enabled) 0x01 else 0x00
            val reply = sendAndAwait(Wireless5Protocol.CMD_FEATURE_SET, byteArrayOf(featureId.toByte(), v))
            val status = reply?.payload?.firstOrNull()?.toInt()?.and(0xFF)
            if (status != null && status != 0x00) {
                _state.update {
                    it.copy(errorBanner = "Neckband refused setting (0x%02X, status=0x%02X).".format(featureId, status))
                }
            }
            if (featureId == Wireless5Protocol.FEATURE_DUAL_DEVICE) {
                // OPPO-PROTOCOL.md §19: follow toggle with 0x0413 phone auto-switch state
                val autoSwitchOffByte: Byte = if (enabled) 0x00 else 0x01
                sendAndAwait(Wireless5Protocol.CMD_PHONE_STATE, byteArrayOf(0x08, 0x00, autoSwitchOffByte))
                delay(200)
                readDualDevices()
            }
            if (featureId == Wireless5Protocol.FEATURE_GAME_MODE) {
                // Firmware confirms Game Mode ~500-1000ms after ack
                delay(650)
            } else {
                delay(120)
            }
            readFeatures()
        }
    }

    fun setEqPreset(preset: EqPreset) {
        scope.launch {
            sendAndAwait(Wireless5Protocol.CMD_EQ_SET, byteArrayOf(preset.slot.toByte()))
            delay(150)
            readEqState()
            if (_state.value.hasDynamicBandsSupport) {
                readDynamicBands()
            }
        }
    }

    fun setDynamicBand(band: Int, level: Int) {
        scope.launch {
            val clamped = level.coerceIn(-5, 5)
            // Optimistically update slider position while writing, then read back hardware state
            _state.update { st ->
                val cur = st.dynamicBands
                val updated = when (band) {
                    1 -> cur.copy(low = clamped)
                    2 -> cur.copy(mid = clamped)
                    3 -> cur.copy(high = clamped)
                    else -> cur
                }
                st.copy(dynamicBands = updated)
            }
            sendAndAwait(
                Wireless5Protocol.CMD_DYNAMIC_BAND_SET,
                Wireless5Protocol.buildDynamicBandWrite(band, clamped)
            )
            delay(150)
            readDynamicBands()
        }
    }

    fun setButtonBinding(pressAction: ButtonPressAction, fn: ButtonFunction) {
        scope.launch {
            val currentTable = _state.value.gestures.toMutableList()
            if (currentTable.isEmpty()) {
                readGestures()
                return@launch
            }
            var replaced = false
            for (i in currentTable.indices) {
                val e = currentTable[i]
                if (e.deviceType == 0x01 && e.button == 0x01 && e.action == pressAction.actionByte) {
                    currentTable[i] = e.copy(function = fn.fnByte)
                    replaced = true
                }
            }
            if (!replaced) {
                currentTable.add(
                    GestureEntry(
                        deviceType = 0x01,
                        button = 0x01,
                        action = pressAction.actionByte,
                        function = fn.fnByte
                    )
                )
            }
            sendAndAwait(Wireless5Protocol.CMD_GESTURES_SET, Wireless5Protocol.encodeGestures(currentTable))
            delay(150)
            readGestures()
            val verified = _state.value.gestures.firstOrNull {
                it.deviceType == 0x01 && it.button == 0x01 && it.action == pressAction.actionByte
            }
            if (verified != null && verified.function != fn.fnByte) {
                _state.update {
                    it.copy(errorBanner = "Neckband did not apply ${pressAction.label} -> ${fn.label}.")
                }
            }
        }
    }

    fun performDualDeviceAction(entry: DualDeviceEntry, actionCode: Int) {
        scope.launch {
            val payload = ByteArray(1 + entry.rawMacBytes.size + 1)
            payload[0] = 0x01
            entry.rawMacBytes.copyInto(payload, destinationOffset = 1)
            payload[1 + entry.rawMacBytes.size] = actionCode.toByte()
            sendAndAwait(Wireless5Protocol.CMD_DEVICE_ACTION, payload)
            delay(400)
            readDualDevices()
        }
    }

    fun toggleFindNeckband() {
        scope.launch {
            val next = !_state.value.findingNeckband
            val reply = sendAndAwait(Wireless5Protocol.CMD_FIND_BUDS, byteArrayOf(if (next) 0x01 else 0x00))
            val status = reply?.payload?.firstOrNull()?.toInt()?.and(0xFF)
            if (status == 0x00 || status == null) {
                _state.update { it.copy(findingNeckband = next) }
            }
        }
    }

    // ---- Low-level RFCOMM Send & Reply Await ----

    private suspend fun sendAndAwait(
        cmd: Int,
        payload: ByteArray = ByteArray(0),
        seqOverride: Int? = null,
        timeoutMs: Long = 2200L
    ): OpoPacket? {
        val out = outputStream ?: return null
        val seq = seqOverride ?: nextSeq()
        val deferred = CompletableDeferred<OpoPacket>()
        val key = replyKey(cmd, seq)
        pendingReplies[key] = deferred

        val frame = OpoFrame.encodeWhole(cmd, seq, payload)
        val sent = writeMutex.withLock {
            try {
                logLine("TX cmd=0x%04X seq=0x%02X [%s]".format(cmd, seq, OpoFrame.toHex(frame)))
                out.write(frame)
                out.flush()
                true
            } catch (_: IOException) {
                false
            }
        }
        if (!sent) {
            pendingReplies.remove(key)
            return null
        }

        val reply = withTimeoutOrNull(timeoutMs) { deferred.await() }
        if (reply == null) {
            pendingReplies.remove(key)
        }
        return reply
    }

    private suspend fun sendReplyRaw(cmd: Int, seq: Int, payload: ByteArray) {
        val out = outputStream ?: return
        val frame = OpoFrame.encodeWhole(cmd, seq, payload)
        writeMutex.withLock {
            runCatching {
                logLine("TX(ans) cmd=0x%04X seq=0x%02X [%s]".format(cmd, seq, OpoFrame.toHex(frame)))
                out.write(frame)
                out.flush()
            }
        }
    }

    private fun nextSeq(): Int {
        val cur = seqCounter
        seqCounter = if (seqCounter >= 0xBF) 0x10 else seqCounter + 1
        return cur
    }

    private fun replyKey(cmd: Int, seq: Int): Long =
        ((cmd.toLong() and 0xFFFFL) shl 8) or (seq.toLong() and 0xFFL)

    private fun logLine(line: String) {
        _state.update { st ->
            val updated = (st.packetLog + line).takeLast(120)
            st.copy(packetLog = updated)
        }
    }
}
