package com.example

import com.example.usb.CanonEosConstants
import com.example.usb.PtpProtocol
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PtpProtocolTest {

    @Test
    fun encodeAndDecodeCommandHeader_roundTripsCorrectly() {
        val raw = PtpProtocol.encodeCommand(
            opCode = CanonEosConstants.OC_EOS_REMOTE_RELEASE_ON,
            transactionId = 42,
            params = intArrayOf(CanonEosConstants.RELEASE_FULL_PRESS),
        )
        val decoded = PtpProtocol.decodeHeader(raw)
        assertNotNull(decoded)
        assertEquals(16, decoded!!.length)
        assertEquals(CanonEosConstants.CONTAINER_COMMAND, decoded.type)
        assertEquals(CanonEosConstants.OC_EOS_REMOTE_RELEASE_ON, decoded.code)
        assertEquals(42, decoded.transactionId)
        assertArrayEquals(intArrayOf(CanonEosConstants.RELEASE_FULL_PRESS), PtpProtocol.decodeResponseParams(decoded.payload))
    }

    @Test
    fun encodeEosPropertyPayload_setsExpectedLengthAndValues() {
        val payload = PtpProtocol.encodeEosPropertyPayload(
            propertyCode = CanonEosConstants.DPC_EOS_APERTURE,
            value = 0x20,
        )
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(12, buf.int)
        assertEquals(CanonEosConstants.DPC_EOS_APERTURE, buf.int)
        assertEquals(0x20, buf.int)
    }

    @Test
    fun parseEosEvents_extractsPropertyUpdatesAndAfStatus() {
        val buf = ByteBuffer.allocate(16 + 12).order(ByteOrder.LITTLE_ENDIAN)
        // Event 1: Prop value changed (aperture -> f/4.0 = 0x28)
        buf.putInt(16)
        buf.putInt(CanonEosConstants.EC_EOS_PROP_VALUE_CHANGED)
        buf.putInt(CanonEosConstants.DPC_EOS_APERTURE)
        buf.putInt(0x28)
        // Event 2: AF Result (success = 1)
        buf.putInt(12)
        buf.putInt(CanonEosConstants.EC_EOS_AF_RESULT)
        buf.putInt(1)

        val batch = PtpProtocol.parseEosEvents(buf.array())
        assertEquals(1, batch.propertyUpdates.size)
        assertEquals(CanonEosConstants.DPC_EOS_APERTURE, batch.propertyUpdates[0].propertyCode)
        assertEquals(0x28, batch.propertyUpdates[0].value)
        assertEquals(true, batch.afSuccess)
    }

    @Test
    fun extractLiveViewJpeg_handlesStructuredEvfChunk() {
        val fakeJpeg = byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(),
            0x00, 0x10, 0x4A, 0x46, 0xFF.toByte(), 0xD9.toByte(),
        )
        val chunkSize = 8 + fakeJpeg.size
        val buf = ByteBuffer.allocate(chunkSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(chunkSize)
        buf.putInt(1) // EVF JPEG chunk type
        buf.put(fakeJpeg)

        val extracted = PtpProtocol.extractLiveViewJpeg(buf.array())
        assertNotNull(extracted)
        assertArrayEquals(fakeJpeg, extracted)
    }

    @Test
    fun exposureLookupTables_formatCanonCodes() {
        assertEquals("f/2.8", CanonEosConstants.formatAperture(0x20))
        assertEquals("1/125", CanonEosConstants.formatShutter(0x70))
        assertEquals("400", CanonEosConstants.formatIso(0x58))
        assertTrue(CanonEosConstants.formatExposureComp(0x03) == "+0.3")
    }
}
