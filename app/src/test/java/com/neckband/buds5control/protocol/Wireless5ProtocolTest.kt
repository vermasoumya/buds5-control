package com.neckband.buds5control.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Wireless5ProtocolTest {

    @Test
    fun `encode and decode live handshake frame`() {
        val encoded = OpoFrame.encodeWhole(Wireless5Protocol.CMD_HANDSHAKE, 0x01)
        assertArrayEquals(
            byteArrayOf(0xAA.toByte(), 0x07, 0x00, 0x00, 0x00, 0x01, 0x01, 0x00, 0x00),
            encoded
        )
        val framer = OpoStreamFramer()
        val parsed = framer.feed(encoded)
        assertEquals(1, parsed.size)
        assertEquals(0x0100, parsed[0].cmd)
        assertEquals(0x01, parsed[0].seq)
        assertEquals(0, parsed[0].payload.size)
    }

    @Test
    fun `decode sliced multi-part frame`() {
        val s1 = byteArrayOf(0xAA.toByte(), 0x08, 0x01, 0x00, 0x00, 0x06, 0x81.toByte(), 0xF0.toByte(), 0x04, 0x00)
        val s2 = byteArrayOf(0xAA.toByte(), 0x07, 0x03, 0x00, 0x01, 0x00, 0x01, 0x01, 0x3C)
        val framer = OpoStreamFramer()
        assertTrue(framer.feed(s1).isEmpty())
        val done = framer.feed(s2)
        assertEquals(1, done.size)
        assertEquals(0x8106, done[0].cmd)
        assertEquals(0xF0, done[0].seq)
        val battery = Wireless5Protocol.parseBattery(done[0].payload, isPush = false)
        assertEquals(60 to false, battery)
    }

    @Test
    fun `parse live Wireless 5 ANC bitmap product id firmware and gestures`() {
        val bitmapPayload = byteArrayOf(0x00, 0xBF.toByte(), 0x1F, 0xDA.toByte(), 0x20, 0x45, 0x04, 0x40, 0x00)
        val bits = Wireless5Protocol.parseBitmap(bitmapPayload)
        assertTrue(Wireless5Protocol.hasDynamicSoundBitmap(bits))

        val pidPayload = byteArrayOf(0x00, 0x12, 0x14, 0x05)
        assertEquals("051412", Wireless5Protocol.parseProductId(pidPayload))

        val fwPayload = byteArrayOf(0x00, 0x01) + "1,2,1.1.0.64".toByteArray(Charsets.UTF_8)
        assertEquals("1.1.0.64", Wireless5Protocol.parseFirmware(fwPayload))

        val gesturePayload = byteArrayOf(
            0x00, 0x05,
            0x01, 0x01, 0x01, 0x01,
            0x01, 0x01, 0x02, 0x06,
            0x01, 0x01, 0x03, 0x05,
            0x01, 0x01, 0x04, 0x03,
            0x01, 0x04, 0x01, 0x08
        )
        val gestures = Wireless5Protocol.parseGestures(gesturePayload)
        assertNotNull(gestures)
        assertEquals(5, gestures!!.size)
        assertEquals(0x04, gestures[4].button)
        assertEquals(0x08, gestures[4].function)
    }

    @Test
    fun `parse live dual device list and dynamic bands`() {
        val dualPayload = byteArrayOf(
            0x00, 0x01,
            0xBC.toByte(), 0x03, 0x58, 0x0C, 0x9A.toByte(), 0x71,
            0x09, 0x02, 0x01, 0x06, 0x53, 0x4F, 0x55, 0x4D, 0x59, 0x41
        )
        val list = Wireless5Protocol.parseDualDevices(dualPayload, isPush = false)
        assertNotNull(list)
        assertEquals(1, list!!.size)
        assertEquals("SOUMYA", list[0].name)
        assertEquals("71:9A:0C:58:03:BC", list[0].displayMac)
        assertTrue(list[0].isConnected)
        assertTrue(list[0].isThisPhone)

        val bandsPayload = byteArrayOf(
            0x00, 0x03,
            0xFB.toByte(), 0x05, 0x03, 0x01,
            0xFB.toByte(), 0x05, 0xFD.toByte(), 0x02,
            0xFB.toByte(), 0x05, 0x02, 0x03
        )
        val bands = Wireless5Protocol.parseDynamicBands(bandsPayload)
        assertEquals(DynamicBands(low = 3, mid = -3, high = 2), bands)
    }

    @Test
    fun `anc set and decode round trip`() {
        val med = Wireless5Protocol.buildAncSetPayload(AncStrength.MEDIUM.bit)
        assertArrayEquals(byteArrayOf(0x01, 0x01, 0x10), med)
        assertEquals(AncTopMode.ANC to AncStrength.MEDIUM, Wireless5Protocol.decodeAncFromMask(0x10))
        assertEquals(AncTopMode.TRANSPARENCY to null, Wireless5Protocol.decodeAncFromMask(0x02))
        assertEquals(AncTopMode.OFF to null, Wireless5Protocol.decodeAncFromMask(0x01))
    }
}
