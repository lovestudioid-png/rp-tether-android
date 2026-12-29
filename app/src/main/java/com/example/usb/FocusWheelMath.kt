package com.example.usb

import kotlin.math.abs
import kotlin.math.sign

/**
 * Sensitivity presets for the smooth cinema follow-focus wheel and hold buttons.
 * Controls how many pixels of vertical drag equal one focus notch and which
 * Canon OC_EOS_DRIVE_LENS step sizes / repeat delays are used.
 */
enum class FocusWheelSpeed(
    val label: String,
    val shortLabel: String,
    val pxPerNotch: Float,
    val holdDelayMs: Long,
) {
    FINE("FINE", "F", 34f, 70L),
    NORMAL("NORM", "N", 24f, 48L),
    FAST("FAST", "HI", 16f, 36L),
}

data class FocusDriveDecision(
    val stepCode: Int,
    val consumedNotches: Int,
    val stepDelta: Int,
)

/**
 * Tracks relative focus position and optional near/far stops.
 * Limits can be set by user 1-tap calibration (SET N / SET ∞) OR automatically
 * when the camera rejects OC_EOS_DRIVE_LENS at a mechanical lens stop.
 */
data class FocusRangeState(
    val positionSteps: Int = 0,
    val nearLimitSteps: Int? = null,
    val farLimitSteps: Int? = null,
    val nearHardwareStop: Boolean = false,
    val farHardwareStop: Boolean = false,
) {
    val hasNearLimit: Boolean get() = nearLimitSteps != null || nearHardwareStop
    val hasFarLimit: Boolean get() = farLimitSteps != null || farHardwareStop
    val hasAnyLimit: Boolean get() = hasNearLimit || hasFarLimit
    val hasCalibratedSpan: Boolean
        get() = nearLimitSteps != null && farLimitSteps != null && farLimitSteps > nearLimitSteps

    val isAtNearLimit: Boolean
        get() = nearHardwareStop || (nearLimitSteps != null && positionSteps <= nearLimitSteps)

    val isAtFarLimit: Boolean
        get() = farHardwareStop || (farLimitSteps != null && positionSteps >= farLimitSteps)

    /** Normalized 0f (NEAR) .. 1f (FAR) when both calibrated limits exist, else null. */
    val normalizedProgress: Float?
        get() {
            val near = nearLimitSteps ?: return null
            val far = farLimitSteps ?: return null
            val span = far - near
            if (span <= 0) return null
            return ((positionSteps - near).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        }

    fun canDrive(direction: Int): Boolean = when {
        direction < 0 -> !isAtNearLimit
        direction > 0 -> !isAtFarLimit
        else -> false
    }

    /** Remaining allowed step magnitude in [direction] (-1 near, +1 far), or Int.MAX_VALUE if unlimited. */
    fun remainingSteps(direction: Int): Int = when {
        direction < 0 -> when {
            nearHardwareStop -> 0
            nearLimitSteps != null -> (positionSteps - nearLimitSteps).coerceAtLeast(0)
            else -> Int.MAX_VALUE
        }
        direction > 0 -> when {
            farHardwareStop -> 0
            farLimitSteps != null -> (farLimitSteps - positionSteps).coerceAtLeast(0)
            else -> Int.MAX_VALUE
        }
        else -> 0
    }

    fun applyExecutedSteps(deltaSteps: Int): FocusRangeState {
        if (deltaSteps == 0) return this
        return copy(
            positionSteps = positionSteps + deltaSteps,
            nearHardwareStop = if (deltaSteps > 0) false else nearHardwareStop,
            farHardwareStop = if (deltaSteps < 0) false else farHardwareStop,
        )
    }

    fun markNearLimitHere(): FocusRangeState = copy(
        nearLimitSteps = positionSteps,
        farLimitSteps = farLimitSteps?.takeIf { it > positionSteps },
        nearHardwareStop = false,
    )

    fun markFarLimitHere(): FocusRangeState = copy(
        farLimitSteps = positionSteps,
        nearLimitSteps = nearLimitSteps?.takeIf { it < positionSteps },
        farHardwareStop = false,
    )

    fun markHardwareStop(direction: Int): FocusRangeState = when {
        direction < 0 -> copy(nearHardwareStop = true, nearLimitSteps = positionSteps)
        direction > 0 -> copy(farHardwareStop = true, farLimitSteps = positionSteps)
        else -> this
    }

    fun clear(): FocusRangeState = FocusRangeState()
}

/**
 * Pure Kotlin math translating accumulated follow-focus wheel drag notches
 * into smooth, non-flooding, limit-aware Canon EOS OC_EOS_DRIVE_LENS commands.
 * Positive notches drive toward infinity (FAR); negative toward macro (NEAR).
 */
object FocusWheelMath {
    const val DEFAULT_MAX_PENDING_NOTCHES = 16

    fun clampPending(value: Int, maxAbs: Int = DEFAULT_MAX_PENDING_NOTCHES): Int =
        value.coerceIn(-maxAbs, maxAbs)

    /**
     * Merges a new drag delta with any pending notches.
     * Reversing direction immediately flushes opposing backlog so the lens
     * never overshoots or hunts backward after you stop or change direction.
     */
    fun mergePending(
        current: Int,
        delta: Int,
        maxAbs: Int = DEFAULT_MAX_PENDING_NOTCHES,
    ): Int {
        if (delta == 0) return clampPending(current, maxAbs)
        if (current != 0 && current.sign != delta.sign) {
            return clampPending(delta, maxAbs)
        }
        return clampPending(current + delta, maxAbs)
    }

    fun stepDeltaForCode(stepCode: Int): Int = when (stepCode) {
        CanonEosConstants.LENS_NEAR_1 -> -1
        CanonEosConstants.LENS_NEAR_2 -> -2
        CanonEosConstants.LENS_NEAR_3 -> -3
        CanonEosConstants.LENS_FAR_1 -> 1
        CanonEosConstants.LENS_FAR_2 -> 2
        CanonEosConstants.LENS_FAR_3 -> 3
        else -> 0
    }

    fun stepCodeFor(direction: Int, size: Int): Int {
        val clamped = size.coerceIn(1, 3)
        return when {
            direction > 0 && clamped == 3 -> CanonEosConstants.LENS_FAR_3
            direction > 0 && clamped == 2 -> CanonEosConstants.LENS_FAR_2
            direction > 0 -> CanonEosConstants.LENS_FAR_1
            clamped == 3 -> CanonEosConstants.LENS_NEAR_3
            clamped == 2 -> CanonEosConstants.LENS_NEAR_2
            else -> CanonEosConstants.LENS_NEAR_1
        }
    }

    fun holdStepCodeForSpeed(direction: Int, speed: FocusWheelSpeed): Int {
        val size = when (speed) {
            FocusWheelSpeed.FINE -> 1
            FocusWheelSpeed.NORMAL -> 2
            FocusWheelSpeed.FAST -> 3
        }
        return stepCodeFor(direction, size)
    }

    fun nextDriveStep(
        pendingNotches: Int,
        speed: FocusWheelSpeed,
        maxStepAllowed: Int = 3,
    ): FocusDriveDecision? {
        if (pendingNotches == 0 || maxStepAllowed <= 0) return null
        val mag = abs(pendingNotches)
        val dir = pendingNotches.sign

        val rawSize = when (speed) {
            FocusWheelSpeed.FINE -> 1
            FocusWheelSpeed.NORMAL -> if (mag >= 4) 2 else 1
            FocusWheelSpeed.FAST -> when {
                mag >= 4 -> 3
                mag >= 2 -> 2
                else -> 1
            }
        }
        val stepSize = rawSize.coerceAtMost(maxStepAllowed).coerceAtMost(mag).coerceIn(1, 3)

        return FocusDriveDecision(
            stepCode = stepCodeFor(dir, stepSize),
            consumedNotches = dir * stepSize,
            stepDelta = dir * stepSize,
        )
    }
}
