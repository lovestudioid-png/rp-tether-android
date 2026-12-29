package com.example.usb

/**
 * Physical mode dial positions of the Canon EOS RP in exact clockwise order
 * starting from the white index mark at Manual (M).
 *
 * Order matches the physical EOS RP top dial:
 * M -> B -> C1 -> C2 -> C3 -> Movie -> SCN -> A+ -> Fv -> P -> Tv -> Av -> (wrap to M)
 */
enum class EosRpDialMode(
    val dialIndex: Int,
    val shortLabel: String,
    val fullLabel: String,
    val isVideo: Boolean,
) {
    M(0, "M", "Manual", false),
    B(1, "B", "Bulb", false),
    C1(2, "C1", "Custom 1", false),
    C2(3, "C2", "Custom 2", false),
    C3(4, "C3", "Custom 3", false),
    MOVIE(5, "Movie", "Video / Movie", true),
    SCN(6, "SCN", "Special Scene", false),
    A_PLUS(7, "A+", "Scene Intel. Auto", false),
    FV(8, "Fv", "Flexible Priority", false),
    P(9, "P", "Program AE", false),
    TV(10, "Tv", "Shutter Priority", false),
    AV(11, "Av", "Aperture Priority", false);

    fun step(delta: Int): EosRpDialMode {
        val count = entries.size
        val next = ((dialIndex + delta) % count + count) % count
        return entries[next]
    }

    fun stepInRing(delta: Int, ring: List<EosRpDialMode>): EosRpDialMode {
        if (ring.isEmpty()) return step(delta)
        val idx = ring.indexOf(this)
        if (idx < 0) return step(delta)
        val count = ring.size
        val next = ((idx + delta) % count + count) % count
        return ring[next]
    }

    /**
     * Shortest signed step from this mode to [target] on the circular dial ring.
     * Positive = clockwise, negative = counter-clockwise.
     */
    fun shortestDeltaTo(target: EosRpDialMode): Int {
        val count = entries.size
        val raw = target.dialIndex - dialIndex
        return when {
            raw > count / 2 -> raw - count
            raw < -count / 2 -> raw + count
            else -> raw
        }
    }

    fun shortestDeltaToInRing(target: EosRpDialMode, ring: List<EosRpDialMode>): Int {
        if (ring.size < 2) return shortestDeltaTo(target)
        val fromIdx = ring.indexOf(this)
        val toIdx = ring.indexOf(target)
        if (fromIdx < 0 || toIdx < 0) return shortestDeltaTo(target)
        val count = ring.size
        val raw = toIdx - fromIdx
        return when {
            raw > count / 2 -> raw - count
            raw < -count / 2 -> raw + count
            else -> raw
        }
    }

    companion object {
        fun fromIndex(index: Int): EosRpDialMode {
            val count = entries.size
            return entries[((index % count) + count) % count]
        }

        fun fromNameOrNull(name: String): EosRpDialMode? =
            entries.find { it.name == name }
    }
}

/**
 * Tracks the physical Canon EOS RP mode dial rotation anchored at Photo Manual (M).
 *
 * Because Canon EOS RP firmware variants and custom modes (C1/C2/C3) can emit
 * shooting mode codes (DPC 0xD105) that differ from legacy DSLR lookup tables,
 * this tracker:
 *  1. Always starts anchored at [EosRpDialMode.M] on session connect.
 *  2. Binds each observed raw 0xD105 code to its exact physical dial notch.
 *  3. Steps unseen codes along the real 12-notch EOS RP dial ring in the active
 *     rotation direction (+1 CW / -1 CCW), snapping immediately when hardware
 *     clues confirm Movie or Bulb.
 *  4. Supports user calibration (1-tap assign or reset to M) and persistence.
 */
class EosRpDialTracker {
    data class UpdateResult(
        val previousMode: EosRpDialMode,
        val currentMode: EosRpDialMode,
        val rawCode: Int,
        val directionCw: Boolean,
        val source: String,
    ) {
        val modeChanged: Boolean get() = previousMode != currentMode
        val videoToggled: Boolean get() = previousMode.isVideo != currentMode.isVideo
    }

    var currentMode: EosRpDialMode = EosRpDialMode.M
        private set

    var lastRawCode: Int? = null
        private set

    /** True = clockwise (M -> B -> C1 -> ...), false = counter-clockwise (M -> Av -> Tv -> ...). */
    var directionCw: Boolean = true
        private set

    private var activeDialRing: List<EosRpDialMode> = CanonDialRings.EOS_RP
    private val learnedCodeToMode = linkedMapOf<Int, EosRpDialMode>()
    private var anchorAssignedOnConnect = false

    fun setDialRing(ring: List<EosRpDialMode>) {
        if (ring.isNotEmpty()) {
            activeDialRing = ring
        }
    }

    fun currentDialRing(): List<EosRpDialMode> = activeDialRing

    fun loadPersistedMap(encoded: String) {
        learnedCodeToMode.clear()
        if (encoded.isBlank()) return
        encoded.split(",").forEach { entry ->
            val parts = entry.split("=")
            if (parts.size == 2) {
                val code = parts[0].trim().toIntOrNull()
                val mode = EosRpDialMode.fromNameOrNull(parts[1].trim())
                if (code != null && mode != null) {
                    val authoritative = standardCoreMode(code)
                    learnedCodeToMode[code] = authoritative ?: mode
                }
            }
        }
    }

    fun exportPersistedMap(): String =
        learnedCodeToMode.entries.joinToString(",") { (code, mode) -> "$code=${mode.name}" }

    fun learnedCodesSnapshot(): Map<Int, EosRpDialMode> = learnedCodeToMode.toMap()

    fun clearLearnedMap() {
        learnedCodeToMode.clear()
        anchorAssignedOnConnect = false
    }

    /**
     * Resets tracking to Photo Manual (M) when connecting or when the user taps "Set M".
     */
    fun resetToManual(bindCurrentRawCode: Boolean = false): EosRpDialMode {
        currentMode = EosRpDialMode.M
        directionCw = true
        anchorAssignedOnConnect = false
        if (bindCurrentRawCode) {
            lastRawCode?.let { raw ->
                learnedCodeToMode[raw] = EosRpDialMode.M
                anchorAssignedOnConnect = true
            }
        } else {
            lastRawCode = null
        }
        return currentMode
    }

    fun setDirectionCw(clockwise: Boolean) {
        directionCw = clockwise
    }

    /**
     * Manually confirms which physical dial notch the camera is currently on.
     * Binds [lastRawCode] (if received) so future rotations recognize that notch immediately.
     */
    fun assignCurrentMode(mode: EosRpDialMode): UpdateResult {
        val prev = currentMode
        currentMode = mode
        anchorAssignedOnConnect = true
        val raw = lastRawCode
        if (raw != null) {
            // Remove any conflicting old mapping for the same raw code
            learnedCodeToMode[raw] = mode
        }
        val delta = prev.shortestDeltaToInRing(mode, activeDialRing)
        if (delta != 0) directionCw = delta > 0
        return UpdateResult(
            previousMode = prev,
            currentMode = mode,
            rawCode = raw ?: -1,
            directionCw = directionCw,
            source = "manual_calibrate",
        )
    }

    /**
     * Called when camera telemetry unambiguously confirms Movie mode (e.g. RECORD_STATE 3/4
     * or movie-only available property lists).
     */
    fun confirmMovieMode(): UpdateResult {
        val prev = currentMode
        currentMode = EosRpDialMode.MOVIE
        val raw = lastRawCode
        if (raw != null) {
            learnedCodeToMode[raw] = EosRpDialMode.MOVIE
        }
        val delta = prev.shortestDeltaToInRing(EosRpDialMode.MOVIE, activeDialRing)
        if (delta != 0) directionCw = delta > 0
        return UpdateResult(
            previousMode = prev,
            currentMode = EosRpDialMode.MOVIE,
            rawCode = raw ?: -1,
            directionCw = directionCw,
            source = "movie_telemetry",
        )
    }

    /**
     * Processes a raw DPC_EOS_SHOOTING_MODE (0xD105) event reported by the camera.
     */
    fun onModeEvent(
        rawCode: Int,
        isConfirmedMovie: Boolean = false,
        isConfirmedBulb: Boolean = false,
    ): UpdateResult {
        val prev = currentMode
        val isFirstEvent = !anchorAssignedOnConnect && lastRawCode == null
        lastRawCode = rawCode

        // 1. Hardware telemetry overrides ambiguous codes immediately
        if (isConfirmedMovie) {
            learnedCodeToMode[rawCode] = EosRpDialMode.MOVIE
            anchorAssignedOnConnect = true
            return commit(prev, EosRpDialMode.MOVIE, rawCode, "confirmed_movie")
        }

        // 2. Authoritative Canon EOS EDSDK / libgphoto2 codes take priority over
        //    stale or poisoned learned guesses (fixes random jumping on EOS RP!)
        val coreMode = standardCoreMode(rawCode)
        if (coreMode != null) {
            anchorAssignedOnConnect = true
            learnedCodeToMode[rawCode] = coreMode
            return if (coreMode == prev) {
                UpdateResult(prev, prev, rawCode, directionCw, "unchanged")
            } else {
                commit(prev, coreMode, rawCode, "core_edsdk")
            }
        }

        // 3. Confirmed Bulb (shutter reported as Bulb / 0x0C)
        if (isConfirmedBulb) {
            anchorAssignedOnConnect = true
            learnedCodeToMode[rawCode] = EosRpDialMode.B
            return commit(prev, EosRpDialMode.B, rawCode, "confirmed_bulb")
        }

        // 4. First unknown event on connect: do not permanently poison learned map with M
        if (isFirstEvent) {
            anchorAssignedOnConnect = true
            return UpdateResult(prev, prev, rawCode, directionCw, "unknown_initial")
        }

        // 5. Previously learned raw code for unlisted custom/regional codes
        val learned = learnedCodeToMode[rawCode]
        if (learned != null) {
            return if (learned == prev) {
                UpdateResult(prev, prev, rawCode, directionCw, "unchanged")
            } else {
                commit(prev, learned, rawCode, "learned")
            }
        }

        // 6. Unlisted code during rotation: keep current mode instead of guessing randomly
        return UpdateResult(prev, prev, rawCode, directionCw, "unknown_ignored")
    }

    private fun commit(
        prev: EosRpDialMode,
        next: EosRpDialMode,
        rawCode: Int,
        source: String,
    ): UpdateResult {
        currentMode = next
        val delta = prev.shortestDeltaToInRing(next, activeDialRing)
        if (delta != 0) directionCw = delta > 0
        return UpdateResult(
            previousMode = prev,
            currentMode = next,
            rawCode = rawCode,
            directionCw = directionCw,
            source = source,
        )
    }

    companion object {
        /**
         * Only the universally consistent Canon EOS EDSDK core codes.
         * Ambiguous codes (such as 0x15..0x19, 0x07, 0x0C, 0x0E) are intentionally
         * excluded so rotation tracking & learning never misclassifies Photo modes as Video.
         */
        fun standardCoreMode(code: Int): EosRpDialMode? = when (code) {
            0x00 -> EosRpDialMode.P
            0x01 -> EosRpDialMode.TV
            0x02 -> EosRpDialMode.AV
            0x03 -> EosRpDialMode.M
            0x04 -> EosRpDialMode.B
            0x07 -> EosRpDialMode.C1
            0x09, 0x16 -> EosRpDialMode.A_PLUS
            0x10 -> EosRpDialMode.C2
            0x11 -> EosRpDialMode.C3
            0x14 -> EosRpDialMode.MOVIE
            0x13, 0x19,
            0x0A, 0x0B, 0x0C, 0x0D, 0x0E, 0x0F,
            0x17, 0x18, 0x1B,
            0x1E, 0x1F, 0x20, 0x21, 0x22, 0x23, 0x24, 0x25, 0x26, 0x27,
            0x2D, 0x31, 0x32, 0x33, 0x34 -> EosRpDialMode.SCN
            0x37 -> EosRpDialMode.FV
            else -> null
        }
    }
}
