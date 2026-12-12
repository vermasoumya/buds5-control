package com.neckband.buds5control.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.neckband.buds5control.bluetooth.NeckbandController
import com.neckband.buds5control.bluetooth.NeckbandUiState
import com.neckband.buds5control.bluetooth.PhoneRinger
import com.neckband.buds5control.protocol.AncStrength
import com.neckband.buds5control.protocol.AncTopMode
import com.neckband.buds5control.protocol.ButtonFunction
import com.neckband.buds5control.protocol.ButtonPressAction
import com.neckband.buds5control.protocol.DualDeviceEntry
import com.neckband.buds5control.protocol.EqPreset
import kotlinx.coroutines.flow.StateFlow

class BudsViewModel(application: Application) : AndroidViewModel(application) {
    private val ringer = PhoneRinger(application.applicationContext)
    private val controller = NeckbandController(application.applicationContext, ringer)

    val state: StateFlow<NeckbandUiState> = controller.state
    val isPhoneRinging: StateFlow<Boolean> = ringer.isRinging

    fun onBluetoothPermissionGranted() {
        controller.autoConnectIfPaired()
    }

    fun refreshPairedDevices() = controller.refreshPairedDevices()
    fun connect(address: String) = controller.connect(address)
    fun disconnect() = controller.disconnect()
    fun refreshState() = controller.refreshAllState()
    fun clearError() = controller.clearError()

    fun setAncTopMode(mode: AncTopMode) = controller.setAncTopMode(mode)
    fun setAncStrength(strength: AncStrength) = controller.setAncStrength(strength)
    fun toggleAncCycleMode(mode: AncTopMode) = controller.toggleAncCycleMode(mode)
    fun setFeatureSwitch(featureId: Int, enabled: Boolean) = controller.setFeatureSwitch(featureId, enabled)
    fun setEqPreset(preset: EqPreset) = controller.setEqPreset(preset)
    fun setDynamicBand(band: Int, level: Int) = controller.setDynamicBand(band, level)
    fun setButtonBinding(action: ButtonPressAction, fn: ButtonFunction) = controller.setButtonBinding(action, fn)
    fun performDualAction(entry: DualDeviceEntry, actionCode: Int) = controller.performDualDeviceAction(entry, actionCode)
    fun toggleFindNeckband() = controller.toggleFindNeckband()
    fun stopPhoneRing() = ringer.stopRinging()

    override fun onCleared() {
        super.onCleared()
        ringer.stopRinging()
        controller.disconnect()
    }
}
