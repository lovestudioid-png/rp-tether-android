package com.example

import com.example.cinema.HdmiCaptureHelpers
import com.example.cinema.StorageHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HdmiCaptureHelpersTest {
    @Test
    fun pickBitrateRespectsSupportedCap() {
        assertEquals(80_000_000, HdmiCaptureHelpers.pickBitrateBps(80_000_000, 120_000_000))
        assertEquals(50_000_000, HdmiCaptureHelpers.pickBitrateBps(80_000_000, 55_000_000))
        assertEquals(20_000_000, HdmiCaptureHelpers.pickBitrateBps(60_000_000, 24_000_000))
        assertEquals(60_000_000, HdmiCaptureHelpers.pickBitrateBps(60_000_000, null))
    }

    @Test
    fun pickClosestFpsPrefersExactFixedRange() {
        val ranges = listOf(15 to 30, 30 to 30, 24 to 24, 30 to 60)
        assertEquals(24 to 24, HdmiCaptureHelpers.pickClosestFpsPair(24, ranges))
        assertEquals(30 to 30, HdmiCaptureHelpers.pickClosestFpsPair(30, ranges))
        assertEquals(30 to 60, HdmiCaptureHelpers.pickClosestFpsPair(60, ranges))
        assertNull(HdmiCaptureHelpers.pickClosestFpsPair(30, emptyList()))
    }

    @Test
    fun storageEstimatorComputesMinutesAndHealth() {
        val twentyGb = 20L * 1024L * 1024L * 1024L
        val mins = HdmiCaptureHelpers.estimateRemainingMinutes(twentyGb, 60_000_000, hasAudio = true)
        assert(mins in 40..50) { "Expected ~46m for 20GB at 60Mbps, got $mins" }
        assertEquals(StorageHealth.OK, HdmiCaptureHelpers.storageHealthFor(mins))
        assertEquals(StorageHealth.WARN, HdmiCaptureHelpers.storageHealthFor(10))
        assertEquals(StorageHealth.CRITICAL, HdmiCaptureHelpers.storageHealthFor(3))
        assertEquals(0, HdmiCaptureHelpers.estimateRemainingMinutes(256L * 1024L * 1024L, 60_000_000, false))
    }
}
