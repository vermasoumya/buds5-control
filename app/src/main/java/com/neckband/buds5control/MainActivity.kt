package com.neckband.buds5control

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.neckband.buds5control.bluetooth.ConnectionStatus
import com.neckband.buds5control.bluetooth.NeckbandUiState
import com.neckband.buds5control.protocol.AncStrength
import com.neckband.buds5control.protocol.AncTopMode
import com.neckband.buds5control.protocol.ButtonFunction
import com.neckband.buds5control.protocol.ButtonPressAction
import com.neckband.buds5control.protocol.DualDeviceEntry
import com.neckband.buds5control.protocol.EqPreset
import com.neckband.buds5control.protocol.Wireless5Protocol
import com.neckband.buds5control.ui.BudsViewModel
import com.neckband.buds5control.ui.theme.Buds5Theme
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private val viewModel: BudsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Buds5Theme {
                Buds5ControlApp(viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun Buds5ControlApp(viewModel: BudsViewModel) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    val ringing by viewModel.isPhoneRinging.collectAsState()

    var hasBtPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val btGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            grants[Manifest.permission.BLUETOOTH_CONNECT] == true
        } else {
            true
        }
        hasBtPermission = btGranted
        if (btGranted) {
            viewModel.onBluetoothPermissionGranted()
        }
    }

    LaunchedEffect(hasBtPermission) {
        if (hasBtPermission) {
            viewModel.onBluetoothPermissionGranted()
        } else {
            val perms = buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(Manifest.permission.BLUETOOTH_CONNECT)
                }
            }.toTypedArray()
            if (perms.isNotEmpty()) {
                permLauncher.launch(perms)
            }
        }
    }

    var showDevicePicker by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var editingButtonAction by remember { mutableStateOf<ButtonPressAction?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Buds5 Control",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Offline • Private • Direct RFCOMM",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    if (state.status == ConnectionStatus.CONNECTED) {
                        IconButton(onClick = { viewModel.refreshState() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh device state")
                        }
                    }
                    IconButton(onClick = { showDiagnostics = true }) {
                        Icon(Icons.Rounded.Info, contentDescription = "Protocol diagnostics")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!hasBtPermission) {
                item {
                    PermissionCard(
                        onGrant = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                permLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
                            }
                        }
                    )
                }
            }

            if (ringing) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                                Spacer(Modifier.width(12.dp))
                                Text("Find Phone triggered by neckband", fontWeight = FontWeight.SemiBold)
                            }
                            Button(onClick = { viewModel.stopPhoneRing() }) {
                                Text("Stop")
                            }
                        }
                    }
                }
            }

            state.errorBanner?.let { msg ->
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { viewModel.clearError() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss")
                            }
                        }
                    }
                }
            }

            // 1. Connection & Battery Header
            item {
                HeaderDeviceCard(
                    state = state,
                    hasPermission = hasBtPermission,
                    onPickDevice = {
                        viewModel.refreshPairedDevices()
                        showDevicePicker = true
                    },
                    onReconnect = {
                        val addr = state.deviceAddress
                        if (addr != null) viewModel.connect(addr) else {
                            viewModel.refreshPairedDevices()
                            showDevicePicker = true
                        }
                    },
                    onDisconnect = { viewModel.disconnect() },
                    onToggleFindNeckband = { viewModel.toggleFindNeckband() }
                )
            }

            val connected = state.status == ConnectionStatus.CONNECTED

            // 2. Noise Control (50dB Hybrid ANC + Wind Noise + Physical Noise Button Cycle)
            item {
                SectionCard(
                    title = "Noise Control",
                    icon = Icons.Rounded.Hearing
                ) {
                    val topModes = AncTopMode.entries
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        topModes.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = state.ancTopMode == mode,
                                onClick = { viewModel.setAncTopMode(mode) },
                                enabled = connected,
                                shape = SegmentedButtonDefaults.itemShape(idx, topModes.size)
                            ) {
                                Text(
                                    text = when (mode) {
                                        AncTopMode.ANC -> "ANC"
                                        AncTopMode.TRANSPARENCY -> "Transparency"
                                        AncTopMode.OFF -> "Off"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = state.ancTopMode == AncTopMode.ANC) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            val strengthSubtitle = if (state.ancStrength == AncStrength.SMART && state.smartDetectedStrength != null) {
                                "ANC Strength (Smart active: ${state.smartDetectedStrength!!.shortLabel})"
                            } else {
                                "ANC Strength"
                            }
                            Text(
                                text = strengthSubtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AncStrength.entries.forEach { strength ->
                                    FilterChip(
                                        selected = state.ancStrength == strength,
                                        onClick = { viewModel.setAncStrength(strength) },
                                        enabled = connected,
                                        label = { Text(strength.label) }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider()
                    SwitchRow(
                        title = "Wind Noise Reduction",
                        subtitle = "Reduces wind rush on outdoor calls & listening",
                        checked = state.windNoiseReduction,
                        enabled = connected,
                        onCheckedChange = {
                            viewModel.setFeatureSwitch(Wireless5Protocol.FEATURE_WIND_NOISE, it)
                        }
                    )
                    HorizontalDivider()
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Noise Button Cycle Modes",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AncTopMode.entries.forEach { mode ->
                            val active = (state.ancCycleMask and (1 shl mode.bit)) != 0
                            FilterChip(
                                selected = active,
                                onClick = { viewModel.toggleAncCycleMode(mode) },
                                enabled = connected,
                                label = { Text(mode.label) }
                            )
                        }
                    }
                }
            }

            // 3. Sound Effects, 3-Band Dynamic Audio, 360 Spatial Audio, Vocal Enhancement
            item {
                SectionCard(
                    title = "Sound Effects & EQ",
                    icon = Icons.Rounded.Equalizer
                ) {
                    Text(
                        text = "Sound Profiles",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EqPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = state.eqPreset == preset,
                                onClick = { viewModel.setEqPreset(preset) },
                                enabled = connected,
                                label = { Text(preset.title) }
                            )
                        }
                    }

                    if (state.hasDynamicBandsSupport) {
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider()
                        SwitchRow(
                            title = "Dynamic Audio",
                            subtitle = "3-band Low / Mid / High tonal tuning (-5 to +5)",
                            checked = state.dynamicAudioEnabled,
                            enabled = connected,
                            onCheckedChange = {
                                viewModel.setFeatureSwitch(Wireless5Protocol.FEATURE_DYNAMIC_AUDIO, it)
                            }
                        )
                        AnimatedVisibility(visible = state.dynamicAudioEnabled) {
                            Column(
                                modifier = Modifier.padding(top = 6.dp, bottom = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                BandSliderRow(
                                    label = "Low (Bass)",
                                    value = state.dynamicBands.low,
                                    enabled = connected,
                                    onCommit = { viewModel.setDynamicBand(1, it) }
                                )
                                BandSliderRow(
                                    label = "Mid (Vocals)",
                                    value = state.dynamicBands.mid,
                                    enabled = connected,
                                    onCommit = { viewModel.setDynamicBand(2, it) }
                                )
                                BandSliderRow(
                                    label = "High (Treble)",
                                    value = state.dynamicBands.high,
                                    enabled = connected,
                                    onCommit = { viewModel.setDynamicBand(3, it) }
                                )
                            }
                        }
                    }

                    HorizontalDivider()
                    SwitchRow(
                        title = "360° Spatial Audio",
                        subtitle = "Surround sound processing on the neckband",
                        checked = state.spatialAudio,
                        enabled = connected,
                        onCheckedChange = {
                            viewModel.setFeatureSwitch(Wireless5Protocol.FEATURE_SPATIAL_AUDIO, it)
                        }
                    )
                    HorizontalDivider()
                    SwitchRow(
                        title = "Enhance Voices",
                        subtitle = "Boosts vocal clarity in music and speech",
                        checked = state.vocalEnhancement,
                        enabled = connected,
                        onCheckedChange = {
                            viewModel.setFeatureSwitch(Wireless5Protocol.FEATURE_VOCAL_ENHANCE, it)
                        }
                    )
                }
            }

            // 4. Gaming & Calls
            item {
                SectionCard(
                    title = "Gaming & Calls",
                    icon = Icons.Rounded.SportsEsports
                ) {
                    SwitchRow(
                        title = "Game Mode (45ms Low Latency)",
                        subtitle = "Minimizes Bluetooth audio delay during gaming",
                        checked = state.gameMode,
                        enabled = connected,
                        onCheckedChange = {
                            viewModel.setFeatureSwitch(Wireless5Protocol.FEATURE_GAME_MODE, it)
                        }
                    )
                    HorizontalDivider()
                    SwitchRow(
                        title = "Auto-Answer Incoming Calls",
                        subtitle = "Automatically answers calls when wearing neckband",
                        checked = state.autoAnswerCalls,
                        enabled = connected,
                        onCheckedChange = {
                            viewModel.setFeatureSwitch(Wireless5Protocol.FEATURE_AUTO_ANSWER, it)
                        }
                    )
                    HorizontalDivider()
                    SwitchRow(
                        title = "Find Phone via Neckband",
                        subtitle = "Allows neckband gesture to ring this phone locally",
                        checked = state.findPhoneEnabled,
                        enabled = connected,
                        onCheckedChange = {
                            viewModel.setFeatureSwitch(Wireless5Protocol.FEATURE_FIND_PHONE, it)
                        }
                    )
                }
            }

            // 5. Dual Connection
            item {
                SectionCard(
                    title = "Dual Device Connection",
                    icon = Icons.Rounded.Devices
                ) {
                    SwitchRow(
                        title = "Dual Connection",
                        subtitle = "Stay connected to two Bluetooth devices simultaneously",
                        checked = state.dualConnectionEnabled,
                        enabled = connected,
                        onCheckedChange = {
                            viewModel.setFeatureSwitch(Wireless5Protocol.FEATURE_DUAL_DEVICE, it)
                        }
                    )

                    if (state.dualDevices.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Paired Devices (${state.dualDevices.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        state.dualDevices.forEachIndexed { idx, entry ->
                            DualDeviceRow(
                                entry = entry,
                                enabled = connected,
                                onConnect = {
                                    viewModel.performDualAction(entry, Wireless5Protocol.DEVICE_ACTION_CONNECT)
                                },
                                onDisconnect = {
                                    viewModel.performDualAction(entry, Wireless5Protocol.DEVICE_ACTION_DISCONNECT)
                                },
                                onForget = {
                                    viewModel.performDualAction(entry, Wireless5Protocol.DEVICE_ACTION_FORGET)
                                }
                            )
                            if (idx < state.dualDevices.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                            }
                        }
                    }
                }
            }

            // 6. Button Controls
            item {
                SectionCard(
                    title = "Button Controls",
                    icon = Icons.Rounded.TouchApp
                ) {
                    ButtonPressAction.entries.forEachIndexed { idx, pressAction ->
                        val boundFnByte = state.gestures.firstOrNull {
                            it.deviceType == 0x01 && it.button == 0x01 && it.action == pressAction.actionByte
                        }?.function ?: 0x00
                        val fnLabel = ButtonFunction.entries.firstOrNull { it.fnByte == boundFnByte }?.label
                            ?: "Custom (0x%02X)".format(boundFnByte)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = connected && state.gestures.isNotEmpty()) {
                                    editingButtonAction = pressAction
                                }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pressAction.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Multi-function button",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            AssistChip(
                                onClick = {
                                    if (connected && state.gestures.isNotEmpty()) {
                                        editingButtonAction = pressAction
                                    }
                                },
                                label = { Text(fnLabel) }
                            )
                        }
                        HorizontalDivider()
                    }

                    val noiseBtnEntry = state.gestures.firstOrNull { it.deviceType == 0x01 && it.button == 0x04 }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Noise Button (Single Press)",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Cycles modes configured under Noise Control",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (noiseBtnEntry?.function == 0x08 || noiseBtnEntry == null) "ANC Cycle" else "0x%02X".format(noiseBtnEntry.function),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showDevicePicker) {
        AlertDialog(
            onDismissRequest = { showDevicePicker = false },
            title = { Text("Select Paired Neckband") },
            text = {
                if (state.pairedDevices.isEmpty()) {
                    Text("No paired Bluetooth devices found. Pair your realme Buds Wireless 5 ANC in Android Bluetooth settings first.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.pairedDevices.forEach { dev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        showDevicePicker = false
                                        viewModel.connect(dev.address)
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bluetooth,
                                    contentDescription = null,
                                    tint = if (dev.isLikelyWireless5Anc) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(dev.name, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        dev.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDevicePicker = false }) { Text("Close") }
            }
        )
    }

    editingButtonAction?.let { action ->
        val currentFn = state.gestures.firstOrNull {
            it.deviceType == 0x01 && it.button == 0x01 && it.action == action.actionByte
        }?.function ?: 0x00

        AlertDialog(
            onDismissRequest = { editingButtonAction = null },
            title = { Text(action.label) },
            text = {
                Column {
                    ButtonFunction.entries.forEach { fn ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setButtonBinding(action, fn)
                                    editingButtonAction = null
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = currentFn == fn.fnByte,
                                onClick = {
                                    viewModel.setButtonBinding(action, fn)
                                    editingButtonAction = null
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(fn.label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editingButtonAction = null }) { Text("Cancel") }
            }
        )
    }

    if (showDiagnostics) {
        AlertDialog(
            onDismissRequest = { showDiagnostics = false },
            title = { Text("Device & Protocol Info") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Product ID: ${state.productId ?: "—"}")
                    Text("Firmware: ${state.firmwareVersion ?: "—"}")
                    Text("Protocol Version: ${state.protocolVersion ?: "—"}")
                    Text("Audio Codec: ${state.activeCodec ?: "—"}")
                    Text("Bitmap: ${state.bitmapHex ?: "—"}")
                    Spacer(Modifier.height(6.dp))
                    Text("Recent RFCOMM Frames:", fontWeight = FontWeight.SemiBold)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(8.dp)
                    ) {
                        LazyColumn {
                            items(state.packetLog.asReversed()) { line ->
                                Text(
                                    text = line,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDiagnostics = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun PermissionCard(onGrant: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Security, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("Bluetooth Permission Required", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "This app requests ONLY Bluetooth Connect for your paired neckband. No account, no internet, and no location access.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = onGrant) {
                Text("Allow Bluetooth Connect")
            }
        }
    }
}

@Composable
private fun HeaderDeviceCard(
    state: NeckbandUiState,
    hasPermission: Boolean,
    onPickDevice: () -> Unit,
    onReconnect: () -> Unit,
    onDisconnect: () -> Unit,
    onToggleFindNeckband: () -> Unit
) {
    val isConnected = state.status == ConnectionStatus.CONNECTED
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isConnected) Icons.Rounded.BluetoothConnected else Icons.Rounded.Headphones,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = state.deviceName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = state.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isConnected) Color(0xFF22C55E) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (state.batteryPercent != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (state.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryFull,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "${state.batteryPercent}%",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                }
            }

            if (state.firmwareVersion != null || state.activeCodec != null) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    state.firmwareVersion?.let {
                        Text(
                            text = "FW $it",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    state.activeCodec?.let {
                        Text(
                            text = "Codec: $it",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    state.productId?.let {
                        Text(
                            text = "ID: $it",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isConnected) {
                    Button(
                        onClick = onToggleFindNeckband,
                        colors = if (state.findingNeckband) {
                            ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (state.findingNeckband) "Stop Ringing" else "Find Neckband")
                    }
                    OutlinedButton(onClick = onDisconnect) {
                        Text("Disconnect")
                    }
                } else {
                    Button(
                        onClick = onReconnect,
                        enabled = hasPermission && state.status == ConnectionStatus.DISCONNECTED,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            when (state.status) {
                                ConnectionStatus.CONNECTING -> "Connecting..."
                                ConnectionStatus.INITIALIZING -> "Syncing..."
                                else -> "Connect"
                            }
                        )
                    }
                    OutlinedButton(
                        onClick = onPickDevice,
                        enabled = hasPermission
                    ) {
                        Text("Devices")
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
    }
}

@Composable
private fun BandSliderRow(
    label: String,
    value: Int,
    enabled: Boolean,
    onCommit: (Int) -> Unit
) {
    var localPos by remember(value) { mutableStateOf(value.toFloat()) }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "${if (localPos.roundToInt() > 0) "+" else ""}${localPos.roundToInt()}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = localPos,
            onValueChange = { localPos = it.roundToInt().toFloat() },
            onValueChangeFinished = { onCommit(localPos.roundToInt()) },
            valueRange = -5f..5f,
            steps = 9,
            enabled = enabled
        )
    }
}

@Composable
private fun DualDeviceRow(
    entry: DualDeviceEntry,
    enabled: Boolean,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onForget: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val statusLabel = buildList {
                    if (entry.isThisPhone) add("This device")
                    if (entry.isConnected) add("Connected") else add("Paired")
                    if (entry.isPlaying) add("Playing")
                }.joinToString(" • ")
                Text(
                    text = "$statusLabel (${entry.displayMac})",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (entry.isConnected) Color(0xFF22C55E) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (!entry.isThisPhone) {
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (entry.isConnected) {
                    OutlinedButton(onClick = onDisconnect, enabled = enabled) {
                        Text("Disconnect")
                    }
                } else {
                    OutlinedButton(onClick = onConnect, enabled = enabled) {
                        Text("Connect")
                    }
                }
                TextButton(onClick = onForget, enabled = enabled) {
                    Text("Forget", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
