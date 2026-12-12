package com.neckband.buds5control.protocol

import java.io.ByteArrayOutputStream

data class OpoPacket(
    val cmd: Int,
    val seq: Int,
    val payload: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is OpoPacket) return false
        return cmd == other.cmd && seq == other.seq && payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int {
        var result = cmd
        result = 31 * result + seq
        result = 31 * result + payload.contentHashCode()
        return result
    }
}

object OpoFrame {
    const val SOF: Byte = 0xAA.toByte()
    private const val MAX_FRAME_BYTES = 4096

    fun encodeLeb128(value: Int): ByteArray {
        val out = ByteArrayOutputStream(3)
        var v = value
        do {
            var b = v and 0x7F
            v = v ushr 7
            if (v > 0) b = b or 0x80
            out.write(b)
        } while (v > 0)
        return out.toByteArray()
    }

    fun encodeWhole(cmd: Int, seq: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        val totalLen = 7 + payload.size
        val lenBytes = encodeLeb128(totalLen)
        val out = ByteArray(1 + lenBytes.size + totalLen)
        var i = 0
        out[i++] = SOF
        for (b in lenBytes) out[i++] = b
        out[i++] = 0x00 // whole message
        out[i++] = 0x00
        out[i++] = (cmd and 0xFF).toByte()
        out[i++] = ((cmd ushr 8) and 0xFF).toByte()
        out[i++] = (seq and 0xFF).toByte()
        out[i++] = (payload.size and 0xFF).toByte()
        out[i++] = ((payload.size ushr 8) and 0xFF).toByte()
        payload.copyInto(out, destinationOffset = i)
        return out
    }

    fun toHex(bytes: ByteArray): String =
        bytes.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }
}

class OpoStreamFramer {
    private val buf = ArrayList<Byte>(512)
    private val sliceAssembly = ByteArrayOutputStream()
    private var assembling = false
    private var expectedFsn = 0

    fun feed(data: ByteArray, length: Int = data.size): List<OpoPacket> {
        for (i in 0 until length) {
            buf.add(data[i])
        }
        val packets = ArrayList<OpoPacket>()
        while (buf.size >= 4) {
            if (buf[0] != OpoFrame.SOF) {
                buf.removeAt(0)
                continue
            }
            var idx = 1
            var totalLen = 0
            var shift = 0
            var lenComplete = false
            while (idx < buf.size && idx <= 3) {
                val b = buf[idx].toInt() and 0xFF
                totalLen = totalLen or ((b and 0x7F) shl shift)
                idx++
                if ((b and 0x80) == 0) {
                    lenComplete = true
                    break
                }
                shift += 7
            }
            if (!lenComplete) {
                if (idx > 3) {
                    buf.removeAt(0)
                    continue
                }
                break
            }
            if (totalLen < 4 || totalLen > 4096) {
                buf.removeAt(0)
                continue
            }
            if (buf.size < idx + totalLen) {
                break
            }

            val sliceRaw = buf[idx].toInt() and 0xFF
            val sliceKind = sliceRaw and 0x03
            val rawFrame = ByteArray(totalLen)
            for (k in 0 until totalLen) {
                rawFrame[k] = buf[idx + k]
            }
            repeat(idx + totalLen) { buf.removeAt(0) }

            when (sliceKind) {
                0x00 -> {
                    assembling = false
                    sliceAssembly.reset()
                    if (rawFrame.size >= 7) {
                        parseBody(rawFrame, 2)?.let { packets.add(it) }
                    }
                }
                0x01 -> {
                    if (rawFrame.size >= 3) {
                        sliceAssembly.reset()
                        assembling = true
                        expectedFsn = (rawFrame[2].toInt() and 0xFF) + 1
                        sliceAssembly.write(rawFrame, 3, rawFrame.size - 3)
                    }
                }
                0x02 -> {
                    if (assembling && rawFrame.size >= 3) {
                        val fsn = rawFrame[2].toInt() and 0xFF
                        if (fsn == expectedFsn) {
                            expectedFsn++
                            sliceAssembly.write(rawFrame, 3, rawFrame.size - 3)
                        } else {
                            assembling = false
                            sliceAssembly.reset()
                        }
                    }
                }
                0x03 -> {
                    if (assembling && rawFrame.size >= 3) {
                        val fsn = rawFrame[2].toInt() and 0xFF
                        if (fsn == expectedFsn) {
                            sliceAssembly.write(rawFrame, 3, rawFrame.size - 3)
                            val assembled = sliceAssembly.toByteArray()
                            parseBody(assembled, 0)?.let { packets.add(it) }
                        }
                        assembling = false
                        sliceAssembly.reset()
                    }
                }
            }
        }
        return packets
    }

    private fun parseBody(body: ByteArray, offset: Int): OpoPacket? {
        if (body.size < offset + 5) return null
        val cmd = (body[offset].toInt() and 0xFF) or ((body[offset + 1].toInt() and 0xFF) shl 8)
        val seq = body[offset + 2].toInt() and 0xFF
        val payLen = (body[offset + 3].toInt() and 0xFF) or ((body[offset + 4].toInt() and 0xFF) shl 8)
        val available = (body.size - (offset + 5)).coerceAtLeast(0)
        val actualLen = minOf(payLen, available)
        val payload = body.copyOfRange(offset + 5, offset + 5 + actualLen)
        return OpoPacket(cmd, seq, payload)
    }
}
