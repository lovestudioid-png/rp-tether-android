package com.example

import com.example.usb.CanonEosConstants
import com.example.usb.FocusRangeState
import com.example.usb.FocusWheelMath
import com.example.usb.FocusWheelSpeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    fun normalSpeed_capsStepSizeAtTwoForZeroOvershoot() {
        assertEquals(CanonEosConstants.LENS_FAR_1, FocusWheelMath.nextDriveStep(2, FocusWheelSpeed.NORMAL)?.stepCode)
        assertEquals(CanonEosConstants.LENS_FAR_2, FocusWheelMath.nextDriveStep(4, FocusWheelSpeed.NORMAL)?.stepCode)
        assertEquals(CanonEosConstants.LENS_FAR_2, FocusWheelMath.nextDriveStep(9, FocusWheelSpeed.NORMAL)?.stepCode)
        assertEquals(CanonEosConstants.LENS_NEAR_1, FocusWheelMath.nextDriveStep(-3, FocusWheelSpeed.NORMAL)?.stepCode)
        assertEquals(CanonEosConstants.LENS_NEAR_2, FocusWheelMath.nextDriveStep(-8, FocusWheelSpeed.NORMAL)?.stepCode)
    }

    @Test
    fun fastSpeed_clampsToRemainingLimit() {
        val clamped = FocusWheelMath.nextDriveStep(10, FocusWheelSpeed.FAST, maxStepAllowed = 1)
        assertNotNull(clamped)
        assertEquals(CanonEosConstants.LENS_FAR_1, clamped!!.stepCode)
        assertEquals(1, clamped.stepDelta)
        assertNull(FocusWheelMath.nextDriveStep(5, FocusWheelSpeed.FAST, maxStepAllowed = 0))
    }

    @Test
    fun mergePending_flushesOpposingBacklogOnDirectionReversal() {
        assertEquals(7, FocusWheelMath.mergePending(4, 3))
        assertEquals(16, FocusWheelMath.mergePending(14, 10))
        assertEquals(-1, FocusWheelMath.mergePending(8, -1))
        assertEquals(2, FocusWheelMath.mergePending(-6, 2))
    }

    @Test
    fun focusRangeState_calibratesClampsAndClearsLimits() {
        var range = FocusRangeState()
        assertTrue(range.canDrive(-1))
        assertTrue(range.canDrive(1))
        assertNull(range.normalizedProgress)

        range = range.markNearLimitHere() // near = 0
        range = range.applyExecutedSteps(10)
        range = range.markFarLimitHere() // far = 10
        assertTrue(range.hasCalibratedSpan)
        assertTrue(range.isAtFarLimit)
        assertFalse(range.canDrive(1))
        assertEquals(0, range.remainingSteps(1))
        assertEquals(10, range.remainingSteps(-1))
        assertEquals(1.0f, range.normalizedProgress!!, 0.001f)

        range = range.applyExecutedSteps(-5)
        assertEquals(0.5f, range.normalizedProgress!!, 0.001f)
        assertTrue(range.canDrive(1))
        assertTrue(range.canDrive(-1))

        range = range.markHardwareStop(-1)
        assertTrue(range.isAtNearLimit)
        assertFalse(range.canDrive(-1))
        range = range.applyExecutedSteps(1) // moving away clears hardware stop
        assertFalse(range.nearHardwareStop)

        range = range.clear()
        assertFalse(range.hasAnyLimit)
    }
}
