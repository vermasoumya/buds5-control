package com.neckband.buds5control.protocol

import java.util.UUID

enum class AncTopMode(val label: String, val bit: Int) {
    ANC("Noise Cancellation", 3),
    TRANSPARENCY("Transparency", 1),
    OFF("Off", 0)
}

enum class AncStrength(val label: String, val shortLabel: String, val bit: Int) {
    SMART("Smart", "Smart", 5),
    DEEP("Deep (50dB)", "Deep", 3),
    MEDIUM("Moderate", "Moderate", 4),
    LIGHT("Mild", "Mild", 2)
}

enum class EqPreset(val slot: Int, val title: String, val subtitle: String) {
    NATURE_BALANCE(0, "Nature Balance", "Balanced signature"),
    BASS_BOOST(1, "Bass Boost", "Punchy low-end emphasis"),
    CLEAR_VOCALS(2, "Clear Vocals", "Elevated mid & vocal presence"),
    CLEAR_BASS(3, "Clear Bass", "Tight sub-bass with clear highs")
}

enum class ButtonPressAction(val actionByte: Int, val label: String) {
    SINGLE(0x01, "Single Press"),
    DOUBLE(0x02, "Double Press"),
    TRIPLE(0x03, "Triple Press"),
    HOLD(0x04, "Press & Hold")
}

enum class ButtonFunction(val fnByte: Int, val label: String) {
    NONE(0x00, "None"),
    PLAY_PAUSE(0x01, "Play / Pause"),
    VOICE_ASSISTANT(0x03, "Voice Assistant"),
    PREV_TRACK(0x05, "Previous Track"),
    NEXT_TRACK(0x06, "Next Track"),
    GAME_MODE(0x11, "Game Mode (45ms)")
}

data class GestureEntry(
    val deviceType: Int,
    val button: Int,
    val action: Int,
    val function: Int
)

data class DualDeviceEntry(
    val rawMacBytes: ByteArray,
    val displayMac: String,
    val name: String,
    val isConnected: Boolean,
    val isThisPhone: Boolean,
    val isMainAudio: Boolean,
    val isPlaying: Boolean
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DualDeviceEntry) return false
        return rawMacBytes.contentEquals(other.rawMacBytes) &&
            name == other.name &&
            isConnected == other.isConnected &&
            isThisPhone == other.isThisPhone &&
            isMainAudio == other.isMainAudio &&
            isPlaying == other.isPlaying
    }

    override fun hashCode(): Int {
        var result = rawMacBytes.contentHashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + isConnected.hashCode()
        return result
    }
}

data class DynamicBands(
    val low: Int = 0,
    val mid: Int = 0,
    val high: Int = 0
)

object Wireless5Protocol {
    val SERVICE_UUID_OPO_PRIMARY: UUID = UUID.fromString("0000079A-D102-11E1-9B23-00025B00A5A5")
    val SERVICE_UUID_OPO_ALT: UUID = UUID.fromString("00001107-D102-11E1-9B23-00025B00A5A5")
    val SERVICE_UUID_SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    const val PRODUCT_ID_WIRELESS_5_ANC = "051412"

    // Query commands
    const val CMD_HANDSHAKE = 0x0100
    const val CMD_PRODUCT_ID = 0x0103
    const val CMD_PROTOCOL_VERSION = 0x0104
    const val CMD_FIRMWARE = 0x0105
    const val CMD_BATTERY = 0x0106
    const val CMD_GESTURES_GET = 0x0108
    const val CMD_ANC_GET = 0x010C
    const val CMD_FEATURES_GET = 0x010D
    const val CMD_EQ_GET = 0x010F
    const val CMD_DUAL_GET = 0x0112
    const val CMD_CODEC_GET = 0x0114
    const val CMD_DYNAMIC_BANDS_GET = 0x012C

    // Event commands
    const val CMD_EVENTS_OFFERED = 0x0200
    const val CMD_EVENT_SUBSCRIBE_ONE = 0x0201
    const val CMD_EVENT_PUSH = 0x0204
    const val CMD_EVENTS_SUBSCRIBE = 0x0205

    // Write commands
    const val CMD_FIND_BUDS = 0x0400
    const val CMD_GESTURES_SET = 0x0401
    const val CMD_FEATURE_SET = 0x0403
    const val CMD_ANC_SET = 0x0404
    const val CMD_EQ_SET = 0x0406
    const val CMD_DEVICE_ACTION = 0x040B
    const val CMD_PHONE_STATE = 0x0413
    const val CMD_DYNAMIC_BAND_SET = 0x041B

    // Buds-originated requests / pushes
    const val CMD_REQ_TIME = 0x0500
    const val CMD_REQ_CAMERA_STATE = 0x0501
    const val CMD_REQ_FIND_PHONE = 0x0502
    const val CMD_PUSH_FEATURE = 0x0503
    const val CMD_PUSH_EQ = 0x0504
    const val CMD_PUSH_BASS_BAND = 0x0508
    const val CMD_REQ_APP_CHECK = 0x050C
    const val CMD_REQ_HOST_CAPS = 0x051C
    const val CMD_REQ_SPATIAL_MODE = 0x051D

    // Verified Feature IDs for realme Buds Wireless 5 ANC (051412)
    const val FEATURE_RESERVED_05 = 0x05
    const val FEATURE_GAME_MODE = 0x06
    const val FEATURE_AUTO_ANSWER = 0x08
    const val FEATURE_VOCAL_ENHANCE = 0x09
    const val FEATURE_DUAL_DEVICE = 0x11
    const val FEATURE_WIND_NOISE = 0x1A
    const val FEATURE_SPATIAL_AUDIO = 0x1B
    const val FEATURE_DYNAMIC_AUDIO = 0x1D
    const val FEATURE_FIND_PHONE = 0x26

    val VERIFIED_FEATURE_IDS = byteArrayOf(
        FEATURE_RESERVED_05.toByte(),
        FEATURE_GAME_MODE.toByte(),
        FEATURE_AUTO_ANSWER.toByte(),
        FEATURE_VOCAL_ENHANCE.toByte(),
        FEATURE_DUAL_DEVICE.toByte(),
        FEATURE_WIND_NOISE.toByte(),
        FEATURE_SPATIAL_AUDIO.toByte(),
        FEATURE_DYNAMIC_AUDIO.toByte(),
        FEATURE_FIND_PHONE.toByte()
    )

    // Event push sub-codes (0x0204)
    const val EVENT_BATTERY = 0x01
    const val EVENT_WEARING = 0x02
    const val EVENT_ANC = 0x03
    const val EVENT_GAME_MODE = 0x05
    const val EVENT_DUAL_DEVICES = 0x06
    const val EVENT_GESTURE_FIRED = 0xF1
    const val EVENT_CONN_INFO = 0xF2
    const val EVENT_DIAG_JSON = 0xF4

    const val DEVICE_ACTION_DISCONNECT = 0x00
    const val DEVICE_ACTION_CONNECT = 0x01
    const val DEVICE_ACTION_FORGET = 0x02

    fun parseBitmap(payload: ByteArray): Set<Int> {
        if (payload.isEmpty() || (payload[0].toInt() and 0xFF) != 0) return emptySet()
        val bits = HashSet<Int>()
        for (byteIdx in 1 until payload.size) {
            val b = payload[byteIdx].toInt() and 0xFF
            for (bit in 0 until 8) {
                if ((b and (1 shl bit)) != 0) {
                    bits.add((byteIdx - 1) * 8 + bit)
                }
            }
        }
        return bits
    }

    fun hasDynamicSoundBitmap(bits: Set<Int>): Boolean = 54 in bits

    fun parseProductId(payload: ByteArray): String? {
        if (payload.size < 4 || (payload[0].toInt() and 0xFF) != 0) return null
        val b1 = payload[1].toInt() and 0xFF
        val b2 = payload[2].toInt() and 0xFF
        val b3 = payload[3].toInt() and 0xFF
        return "%02X%02X%02X".format(b3, b2, b1)
    }

    fun parseOfferedEvents(payload: ByteArray): List<Int> {
        if (payload.size < 2 || (payload[0].toInt() and 0xFF) != 0) return emptyList()
        val count = payload[1].toInt() and 0xFF
        val max = minOf(count, payload.size - 2)
        return (0 until max).map { payload[2 + it].toInt() and 0xFF }
    }

    fun parseFirmware(payload: ByteArray): String? {
        if (payload.size < 3 || (payload[0].toInt() and 0xFF) != 0) return null
        val text = payload.copyOfRange(2, payload.size).toString(Charsets.UTF_8).trim()
        val parts = text.split(',')
        val versions = ArrayList<String>()
        var i = 0
        while (i + 2 < parts.size) {
            if (parts[i + 1].trim() == "2") {
                versions.add(parts[i + 2].trim())
            }
            i += 3
        }
        return if (versions.isNotEmpty()) versions.joinToString(" / ") else text
    }

    fun parseBattery(payload: ByteArray, isPush: Boolean): Pair<Int, Boolean>? {
        val start = if (isPush) 0 else {
            if (payload.isEmpty() || (payload[0].toInt() and 0xFF) != 0) return null
            1
        }
        if (payload.size <= start) return null
        val count = payload[start].toInt() and 0xFF
        if (count <= 0 || payload.size < start + 1 + count * 2) return null
        for (i in 0 until count) {
            val part = payload[start + 1 + i * 2].toInt() and 0xFF
            val raw = payload[start + 2 + i * 2].toInt() and 0xFF
            if (part == 0x01) {
                val level = raw and 0x7F
                val charging = (raw and 0x80) != 0
                if (level in 1..100) return level to charging
            }
        }
        return null
    }

    fun parseAncMaskLe(payload: ByteArray, offset: Int): Int? {
        if (payload.size <= offset) return null
        var mask = 0
        val count = minOf(4, payload.size - offset)
        for (i in 0 until count) {
            mask = mask or ((payload[offset + i].toInt() and 0xFF) shl (i * 8))
        }
        return mask
    }

    fun buildAncSetPayload(bit: Int): ByteArray {
        val mask = 1 shl bit
        val byteCount = (bit / 8) + 1
        val out = ByteArray(2 + byteCount)
        out[0] = 0x01
        out[1] = 0x01
        for (i in 0 until byteCount) {
            out[2 + i] = ((mask ushr (i * 8)) and 0xFF).toByte()
        }
        return out
    }

    fun buildAncHoldCyclePayload(mask: Int): ByteArray {
        val bytes = if (mask > 0xFF) 2 else 1
        val out = ByteArray(2 + bytes)
        out[0] = 0x02
        out[1] = 0x01
        for (i in 0 until bytes) {
            out[2 + i] = ((mask ushr (i * 8)) and 0xFF).toByte()
        }
        return out
    }

    fun decodeAncFromMask(mask: Int): Pair<AncTopMode, AncStrength?> {
        return when {
            (mask and (1 shl AncTopMode.OFF.bit)) != 0 -> AncTopMode.OFF to null
            (mask and (1 shl AncTopMode.TRANSPARENCY.bit)) != 0 -> AncTopMode.TRANSPARENCY to null
            (mask and (1 shl AncStrength.SMART.bit)) != 0 -> AncTopMode.ANC to AncStrength.SMART
            (mask and (1 shl AncStrength.MEDIUM.bit)) != 0 -> AncTopMode.ANC to AncStrength.MEDIUM
            (mask and (1 shl AncStrength.DEEP.bit)) != 0 -> AncTopMode.ANC to AncStrength.DEEP
            (mask and (1 shl AncStrength.LIGHT.bit)) != 0 -> AncTopMode.ANC to AncStrength.LIGHT
            else -> AncTopMode.OFF to null
        }
    }

    fun parseFeaturePairs(payload: ByteArray, hasStatusByte: Boolean): Map<Int, Boolean> {
        val countOffset = if (hasStatusByte) {
            if (payload.isEmpty() || (payload[0].toInt() and 0xFF) != 0) return emptyMap()
            1
        } else 0
        if (payload.size <= countOffset) return emptyMap()
        val count = payload[countOffset].toInt() and 0xFF
        val result = LinkedHashMap<Int, Boolean>()
        val availablePairs = (payload.size - (countOffset + 1)) / 2
        val n = minOf(count, availablePairs)
        for (i in 0 until n) {
            val o = countOffset + 1 + i * 2
            val id = payload[o].toInt() and 0xFF
            val value = (payload[o + 1].toInt() and 0xFF) != 0
            result[id] = value
        }
        return result
    }

    fun buildFeaturesQuery(ids: ByteArray = VERIFIED_FEATURE_IDS): ByteArray {
        val out = ByteArray(1 + ids.size)
        out[0] = ids.size.toByte()
        ids.copyInto(out, destinationOffset = 1)
        return out
    }

    fun parseGestures(payload: ByteArray): List<GestureEntry>? {
        if (payload.size < 2 || (payload[0].toInt() and 0xFF) != 0) return null
        val count = payload[1].toInt() and 0xFF
        val available = (payload.size - 2) / 4
        val n = minOf(count, available)
        val out = ArrayList<GestureEntry>(n)
        for (i in 0 until n) {
            val o = 2 + i * 4
            out.add(
                GestureEntry(
                    deviceType = payload[o].toInt() and 0xFF,
                    button = payload[o + 1].toInt() and 0xFF,
                    action = payload[o + 2].toInt() and 0xFF,
                    function = payload[o + 3].toInt() and 0xFF
                )
            )
        }
        return out
    }

    fun encodeGestures(entries: List<GestureEntry>): ByteArray {
        val out = ByteArray(1 + entries.size * 4)
        out[0] = entries.size.toByte()
        entries.forEachIndexed { idx, e ->
            val o = 1 + idx * 4
            out[o] = e.deviceType.toByte()
            out[o + 1] = e.button.toByte()
            out[o + 2] = e.action.toByte()
            out[o + 3] = e.function.toByte()
        }
        return out
    }

    fun parseDynamicBands(payload: ByteArray): DynamicBands? {
        if (payload.size < 2 || (payload[0].toInt() and 0xFF) != 0) return null
        val count = payload[1].toInt() and 0xFF
        var low = 0
        var mid = 0
        var high = 0
        var offset = 2
        repeat(count) {
            if (offset + 4 > payload.size) return@repeat
            // Format: FB 05 <level s8> <band 01|02|03>
            val level = payload[offset + 2].toInt().coerceIn(-5, 5)
            val band = payload[offset + 3].toInt() and 0xFF
            when (band) {
                1 -> low = level
                2 -> mid = level
                3 -> high = level
            }
            offset += 4
        }
        return DynamicBands(low, mid, high)
    }

    fun buildDynamicBandWrite(band: Int, level: Int): ByteArray {
        val clamped = level.coerceIn(-5, 5)
        return byteArrayOf(0xFB.toByte(), 0x05, clamped.toByte(), band.toByte())
    }

    fun parseDualDevices(payload: ByteArray, isPush: Boolean): List<DualDeviceEntry>? {
        val countOffset = if (isPush) 0 else {
            if (payload.isEmpty() || (payload[0].toInt() and 0xFF) != 0) return null
            1
        }
        if (payload.size <= countOffset) return null
        val count = payload[countOffset].toInt() and 0xFF
        var pos = countOffset + 1
        val out = ArrayList<DualDeviceEntry>(count)
        repeat(count) {
            if (pos + 7 > payload.size) return out
            val rawMac = payload.copyOfRange(pos, pos + 6)
            val entryLen = payload[pos + 6].toInt() and 0xFF
            pos += 7
            if (entryLen < 3 || pos + entryLen > payload.size) return out
            val state = payload[pos].toInt() and 0xFF
            val flags = payload[pos + 1].toInt() and 0xFF
            val nameLen = payload[pos + 2].toInt() and 0xFF
            val actualNameLen = minOf(nameLen, entryLen - 3)
            val name = if (actualNameLen > 0) {
                payload.copyOfRange(pos + 3, pos + 3 + actualNameLen).toString(Charsets.UTF_8)
            } else {
                "Bluetooth Device"
            }
            pos += entryLen
            val displayMac = rawMac.reversed().joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
            out.add(
                DualDeviceEntry(
                    rawMacBytes = rawMac,
                    displayMac = displayMac,
                    name = name,
                    isConnected = state == 0x02,
                    isThisPhone = (flags and 0x01) != 0,
                    isMainAudio = (flags and 0x02) != 0,
                    isPlaying = (flags and 0x04) != 0
                )
            )
        }
        return out
    }

    fun codecName(code: Int?): String = when (code) {
        0 -> "SBC"
        1 -> "AAC"
        2 -> "aptX"
        3 -> "LDAC"
        4 -> "aptX HD"
        8 -> "LHDC"
        null -> "—"
        else -> "Codec #$code"
    }
}
