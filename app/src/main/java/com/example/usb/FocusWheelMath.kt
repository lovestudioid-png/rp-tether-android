package com.example.usb

import kotlin.math.abs
import kotlin.math.sign

/**
 * Sensitivity presets for the smooth cinema follow-focus wheel.
 * Controls how many pixels of horizontal drag equal one focus notch and
 * which Canon OC_EOS_DRIVE_LENS step sizes are allowed.
 */
enum class FocusWheelSpeed(
    val label: String,
    val shortLabel: String,
    val pxPerNotch: Float,
) {
    FINE("FINE", "F", 34f),
    NORMAL("NORM", "N", 24f),
    FAST("FAST", "HI", 16f),
}

data class FocusDriveDecision(
    val stepCode: Int,
    val consumedNotches: Int,
)

/**
 * Pure Kotlin math translating accumulated follow-focus wheel drag notches
 * into smooth, non-flooding Canon EOS OC_EOS_DRIVE_LENS commands.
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

    fun nextDriveStep(
        pendingNotches: Int,
        speed: FocusWheelSpeed,
    ): FocusDriveDecision? {
        if (pendingNotches == 0) return null
        val mag = abs(pendingNotches)
        val dir = pendingNotches.sign

        val (stepSize, consumeMag) = when (speed) {
            FocusWheelSpeed.FINE -> 1 to 1
            FocusWheelSpeed.NORMAL -> when {
                mag >= 4 -> 2 to 2
                else -> 1 to 1
            }
            FocusWheelSpeed.FAST -> when {
                mag >= 4 -> 3 to 3
                mag >= 2 -> 2 to 2
                else -> 1 to 1
            }
        }

        val stepCode = when {
            dir > 0 && stepSize == 3 -> CanonEosConstants.LENS_FAR_3
            dir > 0 && stepSize == 2 -> CanonEosConstants.LENS_FAR_2
            dir > 0 -> CanonEosConstants.LENS_FAR_1
            stepSize == 3 -> CanonEosConstants.LENS_NEAR_3
            stepSize == 2 -> CanonEosConstants.LENS_NEAR_2
            else -> CanonEosConstants.LENS_NEAR_1
        }

        return FocusDriveDecision(
            stepCode = stepCode,
            consumedNotches = dir * consumeMag.coerceAtMost(mag),
        )
    }
}
