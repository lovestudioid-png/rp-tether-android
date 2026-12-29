package com.example

import com.example.usb.CanonEosConstants
import com.example.usb.FocusWheelMath
import com.example.usb.FocusWheelSpeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FocusWheelMathTest {

    @Test
    fun zeroPendingNotches_returnsNull() {
        assertNull(FocusWheelMath.nextDriveStep(0, FocusWheelSpeed.FINE))
        assertNull(FocusWheelMath.nextDriveStep(0, FocusWheelSpeed.NORMAL))
        assertNull(FocusWheelMath.nextDriveStep(0, FocusWheelSpeed.FAST))
    }

    @Test
    fun fineSpeed_alwaysUsesSingleStep() {
        val far = FocusWheelMath.nextDriveStep(10, FocusWheelSpeed.FINE)
        assertNotNull(far)
        assertEquals(CanonEosConstants.LENS_FAR_1, far!!.stepCode)
        assertEquals(1, far.consumedNotches)

        val near = FocusWheelMath.nextDriveStep(-10, FocusWheelSpeed.FINE)
        assertNotNull(near)
        assertEquals(CanonEosConstants.LENS_NEAR_1, near!!.stepCode)
        assertEquals(-1, near.consumedNotches)
    }

    @Test
    fun normalSpeed_scalesStepSizeByBacklog() {
        assertEquals(CanonEosConstants.LENS_FAR_1, FocusWheelMath.nextDriveStep(2, FocusWheelSpeed.NORMAL)?.stepCode)
        assertEquals(CanonEosConstants.LENS_FAR_2, FocusWheelMath.nextDriveStep(4, FocusWheelSpeed.NORMAL)?.stepCode)
        assertEquals(CanonEosConstants.LENS_FAR_3, FocusWheelMath.nextDriveStep(7, FocusWheelSpeed.NORMAL)?.stepCode)
        assertEquals(CanonEosConstants.LENS_NEAR_2, FocusWheelMath.nextDriveStep(-3, FocusWheelSpeed.NORMAL)?.stepCode)
        assertEquals(CanonEosConstants.LENS_NEAR_3, FocusWheelMath.nextDriveStep(-8, FocusWheelSpeed.NORMAL)?.stepCode)
    }

    @Test
    fun fastSpeed_rampsUpQuickly() {
        val d = FocusWheelMath.nextDriveStep(3, FocusWheelSpeed.FAST)
        assertNotNull(d)
        assertEquals(CanonEosConstants.LENS_FAR_3, d!!.stepCode)
        assertEquals(3, d.consumedNotches)

        val n = FocusWheelMath.nextDriveStep(-2, FocusWheelSpeed.FAST)
        assertNotNull(n)
        assertEquals(CanonEosConstants.LENS_NEAR_2, n!!.stepCode)
        assertEquals(-2, n.consumedNotches)
    }

    @Test
    fun clampPending_capsRunawayQueue() {
        assertEquals(24, FocusWheelMath.clampPending(100))
        assertEquals(-24, FocusWheelMath.clampPending(-100))
        assertEquals(5, FocusWheelMath.clampPending(5))
    }
}
