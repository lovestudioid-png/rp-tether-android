package com.example.usb

import android.graphics.Bitmap
import com.example.model.CameraGalleryItem
import com.example.model.MediaKind
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * High-level Canon EOS PTP-over-USB controller handling session lifecycle,
 * live view frame streaming, exposure parameter writes, AF/lens drive,
 * shutter release, movie recording, and SD card object browsing across
 * compatible Canon EOS R, RP, M, DSLR, and Rebel camera models.
 */
class CanonCameraController(
    private val transport: CanonUsbTransport,
    private val onLog: (String) -> Unit,
) {
    @Volatile
    private var runtimeCaps: CanonRuntimeCapabilities = CanonRuntimeCapabilities(CanonCameraProfiles.GENERIC_CANON)

    fun configureCapabilities(caps: CanonRuntimeCapabilities) {
        runtimeCaps = caps
    }
    data class LiveFramePacket(
        val bitmap: Bitmap,
        val jpegSizeBytes: Int,
        val timestampMs: Long,
    )

    sealed interface LiveViewResult {
        data class Frame(val packet: LiveFramePacket) : LiveViewResult
        data object NotReady : LiveViewResult
        data object Busy : LiveViewResult
        data class Error(val responseCode: Int) : LiveViewResult
    }

    data class PropertyWriteResult(
        val ok: Boolean,
        val responseCode: Int,
        val label: String,
    )

    private val pendingEvents = java.util.concurrent.ConcurrentLinkedQueue<PtpProtocol.EosEventBatch>()
    @Volatile
    private var consecutiveBusyCount: Int = 0

    fun drainPendingEvents(): List<PtpProtocol.EosEventBatch> {
        val out = mutableListOf<PtpProtocol.EosEventBatch>()
        while (true) {
            val next = pendingEvents.poll() ?: break
            out.add(next)
        }
        return out
    }

    /**
     * Drains up to [maxPages] queued EOS_GetEvent pages into [pendingEvents].
     * Canon EOS RP firmware can hold event bursts across extended sessions;
     * draining prevents property writes from wedging on RC_DEVICE_BUSY (0x2019).
     */
    suspend fun drainEventQueue(maxPages: Int = 3): Int {
        var count = 0
        repeat(maxPages) {
            val batch = pollEvents() ?: return count
            if (batch.propertyUpdates.isEmpty() && batch.availableValues.isEmpty() &&
                batch.addedObjects.isEmpty() && batch.afSuccess == null
            ) {
                return count
            }
            pendingEvents.add(batch)
            count++
            delay(20L)
        }
        return count
    }

    /**
     * Clears common EOS RP firmware states that cause repeating RC_DEVICE_BUSY (0x2019):
     * stuck half-press shutter, lingering Touch-AF lock, active UI_LOCK, and backed-up event queues.
     */
    suspend fun recoverFromBusy() {
        if (!transport.isOpen) return
        onLog("Recovering camera from busy state...")
        try {
            transport.transact(
                CanonEosConstants.OC_EOS_REMOTE_RELEASE_OFF,
                intArrayOf(CanonEosConstants.RELEASE_HALF_PRESS),
                timeoutMs = 1000,
            )
            transport.transact(CanonEosConstants.OC_EOS_AF_CANCEL, timeoutMs = 1000)
            if (runtimeCaps.supportsUiLock) {
                transport.transact(CanonEosConstants.OC_EOS_UI_UNLOCK, timeoutMs = 1200)
            }
            drainEventQueue(maxPages = 3)
            if (runtimeCaps.supportsKeepAlive) {
                transport.transact(CanonEosConstants.OC_EOS_KEEP_DEVICE_ON, timeoutMs = 1000)
            }
            consecutiveBusyCount = 0
            delay(runtimeCaps.profile.propertyWriteBackoffMs.coerceAtLeast(80L))
        } catch (_: Exception) {
        }
    }

    /**
     * Always runs non-cancellably after Touch AF / DoAF / Half-Press so the EOS RP
     * never stays stuck holding a virtual shutter press or AF lock (which makes
     * every camera dial, button, and USB write report BUSY).
     */
    suspend fun releaseFocusAndUnlock(releaseHalfPress: Boolean = true) = withContext(NonCancellable) {
        if (!transport.isOpen) return@withContext
        try {
            if (releaseHalfPress) {
                transport.transact(
                    CanonEosConstants.OC_EOS_REMOTE_RELEASE_OFF,
                    intArrayOf(CanonEosConstants.RELEASE_HALF_PRESS),
                    timeoutMs = 1000,
                )
            }
            transport.transact(CanonEosConstants.OC_EOS_AF_CANCEL, timeoutMs = 1000)
            if (runtimeCaps.supportsUiLock) {
                transport.transact(CanonEosConstants.OC_EOS_UI_UNLOCK, timeoutMs = 1200)
            }
            drainEventQueue(maxPages = 2)
            consecutiveBusyCount = 0
        } catch (_: Exception) {
        }
    }

    /**
     * Lightweight non-cancellable unlock safe during active movie recording:
     * releases UI_LOCK without sending AF_CANCEL or RELEASE_HALF_PRESS_OFF,
     * which disrupt EOS RP Movie Servo AF and lock controls as BUSY.
     */
    suspend fun unlockOnly() = withContext(NonCancellable) {
        if (!transport.isOpen) return@withContext
        try {
            if (runtimeCaps.supportsUiLock) {
                transport.transact(CanonEosConstants.OC_EOS_UI_UNLOCK, timeoutMs = 1200)
            }
            drainEventQueue(maxPages = 1)
            consecutiveBusyCount = 0
        } catch (_: Exception) {
        }
    }

    suspend fun openEosSession(): Result<PtpProtocol.DeviceInfoSummary?> {
        // 1. Open PTP Session (sessionId = 1)
        val openRes = transport.transact(CanonEosConstants.OC_OPEN_SESSION, intArrayOf(1))
        if (!openRes.isOk) {
            val msg = "OpenSession failed: ${CanonEosConstants.responseCodeLabel(openRes.responseCode)}"
            onLog(msg)
            return Result.failure(IllegalStateException(msg))
        }
        onLog("PTP session opened")

        // 2. Query DeviceInfo
        val infoRes = transport.transact(CanonEosConstants.OC_GET_DEVICE_INFO)
        val deviceInfo = if (infoRes.isOk) PtpProtocol.parseDeviceInfo(infoRes.data) else null
        deviceInfo?.let { onLog("Camera: ${it.manufacturer} ${it.model} (FW ${it.deviceVersion})") }

        // 3. Enable Canon EOS Remote Mode & Event Mode
        val remoteRes = transport.transact(CanonEosConstants.OC_EOS_SET_REMOTE_MODE, intArrayOf(1))
        onLog("EOS_SetRemoteMode: ${CanonEosConstants.responseCodeLabel(remoteRes.responseCode)}")

        val eventRes = transport.transact(CanonEosConstants.OC_EOS_SET_EVENT_MODE, intArrayOf(1))
        onLog("EOS_SetEventMode: ${CanonEosConstants.responseCodeLabel(eventRes.responseCode)}")

        // 4. Keep camera awake, read initial property dump WITHOUT discarding it, then unlock physical controls
        transport.transact(CanonEosConstants.OC_EOS_KEEP_DEVICE_ON)
        delay(120L)
        drainEventQueue(maxPages = 3)
        val unlockRes = transport.transact(CanonEosConstants.OC_EOS_UI_UNLOCK, timeoutMs = 1500)
        onLog("EOS_UIUnLock: ${CanonEosConstants.responseCodeLabel(unlockRes.responseCode)}")
        consecutiveBusyCount = 0
        return Result.success(deviceInfo)
    }

    suspend fun closeEosSession() {
        if (!transport.isOpen) return
        try {
            setProperty(CanonEosConstants.DPC_EOS_EVF_OUTPUT_DEVICE, CanonEosConstants.EVF_OUTPUT_TFT, allowBusyRecovery = false)
            transport.transact(CanonEosConstants.OC_EOS_UI_UNLOCK, timeoutMs = 1200)
            transport.transact(CanonEosConstants.OC_EOS_SET_REMOTE_MODE, intArrayOf(0), timeoutMs = 1500)
            transport.transact(CanonEosConstants.OC_CLOSE_SESSION, timeoutMs = 1500)
            onLog("PTP session closed cleanly")
        } catch (_: Exception) {
        }
    }

    suspend fun setLiveViewEnabled(enabled: Boolean): Boolean {
        val primaryOut = if (!enabled) {
            CanonEosConstants.EVF_OUTPUT_TFT
        } else if (runtimeCaps.profile.preferPcOnlyEvfOutput) {
            CanonEosConstants.EVF_OUTPUT_PC
        } else {
            CanonEosConstants.EVF_OUTPUT_TFT_AND_PC
        }
        // Switch EVF output device (0xD1B0) cleanly without triggering aggressive busy-recovery storms.
        // On EOS RP mirrorless bodies, EVF_MODE (0xD1B1) is often already 1 or returns 0x2019 while LCD is live.
        var res = setPropertyDetailed(
            CanonEosConstants.DPC_EOS_EVF_OUTPUT_DEVICE,
            primaryOut,
            allowBusyRecovery = false,
        ).ok
        if (enabled && !res) {
            delay(80L)
            val fallbackOut = if (primaryOut == CanonEosConstants.EVF_OUTPUT_PC) {
                CanonEosConstants.EVF_OUTPUT_TFT_AND_PC
            } else {
                CanonEosConstants.EVF_OUTPUT_PC
            }
            res = setPropertyDetailed(
                CanonEosConstants.DPC_EOS_EVF_OUTPUT_DEVICE,
                fallbackOut,
                allowBusyRecovery = false,
            ).ok
        }
        delay(if (enabled) 60L else 80L)
        val evfMode = setPropertyDetailed(
            CanonEosConstants.DPC_EOS_EVF_MODE,
            if (enabled) 1 else 0,
            allowBusyRecovery = false,
        ).ok
        if (enabled && !res && evfMode) {
            delay(60L)
            res = setPropertyDetailed(
                CanonEosConstants.DPC_EOS_EVF_OUTPUT_DEVICE,
                primaryOut,
                allowBusyRecovery = false,
            ).ok
        }
        if (runtimeCaps.supportsUiLock) {
            transport.transact(CanonEosConstants.OC_EOS_UI_UNLOCK, timeoutMs = 1200)
        }
        if (enabled) {
            delay(150L)
            drainEventQueue(maxPages = 2)
        }
        onLog("LiveView ${if (enabled) "ON" else "OFF"} (mode=$evfMode, out=$res)")
        return res
    }

    suspend fun pollEvents(): PtpProtocol.EosEventBatch? {
        val res = transport.transact(CanonEosConstants.OC_EOS_GET_EVENT, timeoutMs = 2000)
        if (!res.isOk || res.data.isEmpty()) return null
        return PtpProtocol.parseEosEvents(res.data)
    }

    suspend fun fetchLiveViewFrame(): LiveViewResult {
        val res = transport.transact(
            opCode = CanonEosConstants.OC_EOS_GET_VIEWFINDER_DATA,
            params = intArrayOf(0x00100000),
            timeoutMs = 2200,
        )
        return when (res.responseCode) {
            CanonEosConstants.RC_OBJECT_NOT_READY -> LiveViewResult.NotReady
            CanonEosConstants.RC_DEVICE_BUSY -> LiveViewResult.Busy
            CanonEosConstants.RC_OK -> {
                if (res.data.isEmpty()) return LiveViewResult.NotReady
                val jpegBytes = PtpProtocol.extractLiveViewJpeg(res.data) ?: return LiveViewResult.NotReady
                val bitmap = FrameAnalyzer.decodeJpeg(jpegBytes) ?: return LiveViewResult.NotReady
                LiveViewResult.Frame(LiveFramePacket(bitmap, jpegBytes.size, System.currentTimeMillis()))
            }
            else -> LiveViewResult.Error(res.responseCode)
        }
    }

    suspend fun unlockCameraUi(): Boolean {
        val res = transport.transact(CanonEosConstants.OC_EOS_UI_UNLOCK, timeoutMs = 1500)
        return res.isOk
    }

    /**
     * Writes a Canon EOS MovieParam4 (0xD1CD) entry using its exact 44-byte (0x2C)
     * struct format copied from EC_EOS_AVAIL_LIST_CHANGED + EC_EOS_PROP_VALUE_CHANGED tail.
     * Never sends a 12-byte scalar payload (which triggers Err 70 on EOS RP firmware).
     */
    suspend fun setMovieParam4(
        entry: PtpProtocol.MovieParam4Entry,
        tail0: Int = 0,
        tail1: Int = 0,
    ): PropertyWriteResult {
        val payload = PtpProtocol.encodeMovieParam4Payload(entry, tail0, tail1)
        val res = transport.transact(
            opCode = CanonEosConstants.OC_EOS_SET_DEVICE_PROP_VALUE_EX,
            dataOut = payload,
            timeoutMs = 2500,
        )
        val label = CanonEosConstants.responseCodeLabel(res.responseCode)
        val payloadHex = payload.joinToString(" ") { "%02X".format(it) }
        if (res.isOk) {
            consecutiveBusyCount = 0
            onLog("Set MovieParam4 0xD1CD -> ${entry.label} OK")
        } else {
            onLog("Set MovieParam4 0xD1CD (${entry.label}) -> $label (0x${res.responseCode.toString(16)}), sent=[$payloadHex]")
        }
        return PropertyWriteResult(res.isOk, res.responseCode, label)
    }

    suspend fun setPropertyDetailed(
        propertyCode: Int,
        value: Int,
        reUnlockAfter: Boolean = true,
        allowBusyRecovery: Boolean = true,
    ): PropertyWriteResult {
        // Safety guard: EOS RP crashes with Err 70 if sent a 12-byte scalar for 0xD1CD (44-byte struct).
        if (propertyCode == CanonEosConstants.DPC_EOS_MOVIE_PARAM4) {
            onLog("Blocked scalar write to 0xD1CD (requires 44-byte MovieParam4 struct)")
            return PropertyWriteResult(false, CanonEosConstants.RC_INVALID_PARAMETER, "Requires struct")
        }
        val payload = if (propertyCode == CanonEosConstants.DPC_EOS_IMAGE_FORMAT) {
            PtpProtocol.encodeEosImageFormatPayload(propertyCode, value)
        } else {
            PtpProtocol.encodeEosPropertyPayload(propertyCode, value)
        }

        // If the camera has been reporting consecutive busy errors, proactively unwind stuck locks/events first
        if (allowBusyRecovery && consecutiveBusyCount >= 2) {
            recoverFromBusy()
        }

        // Attempt 1: direct write (fast path when camera accepts changes while UI is unlocked)
        var res = transport.transact(
            opCode = CanonEosConstants.OC_EOS_SET_DEVICE_PROP_VALUE_EX,
            dataOut = payload,
            timeoutMs = 2500,
        )
        if (res.isOk) {
            consecutiveBusyCount = 0
            return PropertyWriteResult(true, res.responseCode, "OK")
        }

        if (allowBusyRecovery && res.responseCode == CanonEosConstants.RC_DEVICE_BUSY) {
            consecutiveBusyCount++
            drainEventQueue(maxPages = 2)
            delay(85L)
            res = transport.transact(
                opCode = CanonEosConstants.OC_EOS_SET_DEVICE_PROP_VALUE_EX,
                dataOut = payload,
                timeoutMs = 2500,
            )
            if (res.isOk) {
                consecutiveBusyCount = 0
                return PropertyWriteResult(true, res.responseCode, "OK")
            }
        }

        // On EOS R/RP, keeping UI_UNLOCK active can cause shutter/aperture/ISO writes in M/Av/Tv
        // to reject with DeviceBusy, GeneralError, or AccessDenied until briefly wrapped in a single clean UI_LOCK.
        val shouldRetryWithLock = allowBusyRecovery && (
            res.responseCode == CanonEosConstants.RC_DEVICE_BUSY ||
                res.responseCode == CanonEosConstants.RC_GENERAL_ERROR ||
                res.responseCode == CanonEosConstants.RC_ACCESS_DENIED ||
                res.responseCode == CanonEosConstants.RC_PARAMETER_NOT_SUPPORTED
            )

        if (shouldRetryWithLock && runtimeCaps.supportsUiLock) {
            if (res.responseCode == CanonEosConstants.RC_DEVICE_BUSY) {
                transport.transact(CanonEosConstants.OC_EOS_AF_CANCEL, timeoutMs = 900)
                transport.transact(
                    CanonEosConstants.OC_EOS_REMOTE_RELEASE_OFF,
                    intArrayOf(CanonEosConstants.RELEASE_HALF_PRESS),
                    timeoutMs = 900,
                )
            }
            val lockRes = transport.transact(CanonEosConstants.OC_EOS_UI_LOCK, timeoutMs = 1200)
            try {
                val baseWait = runtimeCaps.profile.propertyWriteBackoffMs.coerceIn(60L, 160L)
                val backoffs = longArrayOf(baseWait, baseWait * 2L)
                for (waitMs in backoffs) {
                    delay(waitMs)
                    res = transport.transact(
                        opCode = CanonEosConstants.OC_EOS_SET_DEVICE_PROP_VALUE_EX,
                        dataOut = payload,
                        timeoutMs = 2500,
                    )
                    if (res.isOk) {
                        consecutiveBusyCount = 0
                        break
                    }
                    if (res.responseCode != CanonEosConstants.RC_DEVICE_BUSY) break
                    drainEventQueue(maxPages = 2)
                }
            } finally {
                // Always release UI lock non-cancellably so physical camera controls never hang on BUSY
                if (lockRes.isOk || (reUnlockAfter && res.responseCode == CanonEosConstants.RC_DEVICE_BUSY)) {
                    withContext(NonCancellable) {
                        delay(35L)
                        transport.transact(CanonEosConstants.OC_EOS_UI_UNLOCK, timeoutMs = 1200)
                    }
                }
            }
        }

        if (allowBusyRecovery && res.responseCode == CanonEosConstants.RC_DEVICE_BUSY) {
            consecutiveBusyCount++
        } else if (res.isOk) {
            consecutiveBusyCount = 0
        }

        val label = CanonEosConstants.responseCodeLabel(res.responseCode)
        if (!res.isOk) {
            onLog("SetProp 0x${propertyCode.toString(16)}=0x${value.toString(16)} -> $label (0x${res.responseCode.toString(16)})")
        }
        return PropertyWriteResult(res.isOk, res.responseCode, label)
    }

    suspend fun setProperty(
        propertyCode: Int,
        value: Int,
        allowBusyRecovery: Boolean = true,
    ): Boolean {
        return setPropertyDetailed(
            propertyCode = propertyCode,
            value = value,
            reUnlockAfter = true,
            allowBusyRecovery = allowBusyRecovery,
        ).ok
    }

    suspend fun halfPressShutter(pressed: Boolean): Boolean {
        val op = if (pressed) CanonEosConstants.OC_EOS_REMOTE_RELEASE_ON else CanonEosConstants.OC_EOS_REMOTE_RELEASE_OFF
        val res = transport.transact(op, intArrayOf(CanonEosConstants.RELEASE_HALF_PRESS), timeoutMs = 2500)
        if (!pressed && runtimeCaps.supportsUiLock) {
            transport.transact(CanonEosConstants.OC_EOS_AF_CANCEL, timeoutMs = 1000)
            transport.transact(CanonEosConstants.OC_EOS_UI_UNLOCK, timeoutMs = 1200)
        }
        return res.isOk
    }

    suspend fun triggerShutter(bulbHoldMs: Long = 0L): Boolean {
        onLog(if (bulbHoldMs > 0L) "Bulb shutter open for ${bulbHoldMs}ms" else "Triggering shutter release")
        val halfOn = transport.transact(
            CanonEosConstants.OC_EOS_REMOTE_RELEASE_ON,
            intArrayOf(CanonEosConstants.RELEASE_HALF_PRESS),
            timeoutMs = 3000,
        )
        if (!halfOn.isOk) {
            onLog("Half-press failed: ${CanonEosConstants.responseCodeLabel(halfOn.responseCode)}")
            return false
        }
        var fullOk = false
        try {
            delay(80)
            val fullOn = transport.transact(
                CanonEosConstants.OC_EOS_REMOTE_RELEASE_ON,
                intArrayOf(CanonEosConstants.RELEASE_FULL_PRESS),
                timeoutMs = 3000,
            )
            fullOk = fullOn.isOk
            if (bulbHoldMs > 0L) {
                delay(bulbHoldMs)
            } else {
                delay(60)
            }
            if (fullOk) {
                onLog("Shutter released successfully")
            } else {
                onLog("Shutter release failed: ${CanonEosConstants.responseCodeLabel(fullOn.responseCode)}")
            }
        } finally {
            withContext(NonCancellable) {
                transport.transact(
                    CanonEosConstants.OC_EOS_REMOTE_RELEASE_OFF,
                    intArrayOf(CanonEosConstants.RELEASE_FULL_PRESS),
                    timeoutMs = 3000,
                )
                transport.transact(
                    CanonEosConstants.OC_EOS_REMOTE_RELEASE_OFF,
                    intArrayOf(CanonEosConstants.RELEASE_HALF_PRESS),
                    timeoutMs = 3000,
                )
            }
        }
        return fullOk
    }

    suspend fun doAutoFocus(): Boolean {
        var res = transport.transact(CanonEosConstants.OC_EOS_DO_AF, timeoutMs = 3000)
        if (res.isOk) return true
        if (res.responseCode == CanonEosConstants.RC_DEVICE_BUSY) {
            delay(120L)
            res = transport.transact(CanonEosConstants.OC_EOS_DO_AF, timeoutMs = 3000)
            if (res.isOk) return true
        }
        // Fallback: remote half-press triggers Dual Pixel AF reliably on EOS RP
        onLog("DoAF -> ${CanonEosConstants.responseCodeLabel(res.responseCode)}, trying half-press AF")
        val pressed = transport.transact(
            CanonEosConstants.OC_EOS_REMOTE_RELEASE_ON,
            intArrayOf(CanonEosConstants.RELEASE_HALF_PRESS),
            timeoutMs = 2500,
        )
        if (pressed.isOk) {
            try {
                delay(450L)
            } finally {
                // NonCancellable ensures half-press is ALWAYS released even if user taps again mid-AF
                withContext(NonCancellable) {
                    transport.transact(
                        CanonEosConstants.OC_EOS_REMOTE_RELEASE_OFF,
                        intArrayOf(CanonEosConstants.RELEASE_HALF_PRESS),
                        timeoutMs = 2500,
                    )
                }
            }
            return true
        }
        return false
    }

    suspend fun setLiveViewAfPosition(
        normalizedX: Float,
        normalizedY: Float,
        isRecording: Boolean = false,
    ): Boolean {
        // Cancel any previous running AF before repositioning.
        // Skip while recording movie: OC_EOS_AF_CANCEL disrupts EOS RP Movie Servo AF and locks controls as BUSY.
        if (!isRecording) {
            transport.transact(CanonEosConstants.OC_EOS_AF_CANCEL, timeoutMs = 1200)
        }

        // Scale to detected camera model's Live View sensor coordinate space (e.g. 6000x4000, 8192x5464, 5472x3648)
        val sensorW = runtimeCaps.sensorWidthUnits.coerceAtLeast(1000).toFloat()
        val sensorH = runtimeCaps.sensorHeightUnits.coerceAtLeast(1000).toFloat()
        val camX = (normalizedX.coerceIn(0.05f, 0.95f) * sensorW).toInt()
        val camY = (normalizedY.coerceIn(0.05f, 0.95f) * sensorH).toInt()

        // Skip TouchAfPosition (0x915B) on older DSLRs known not to support it
        if (runtimeCaps.supportsTouchAfOpcode) {
            var res = transport.transact(
                CanonEosConstants.OC_EOS_TOUCH_AF_POSITION,
                intArrayOf(3, camX, camY),
                timeoutMs = 2200,
            )
            if (res.isOk) {
                onLog("TouchAF(3) set ($camX, $camY)${if (isRecording) " [REC]" else ""}")
                return true
            }
            onLog("TouchAF(3) -> ${CanonEosConstants.responseCodeLabel(res.responseCode)}")

            res = transport.transact(
                CanonEosConstants.OC_EOS_TOUCH_AF_POSITION,
                intArrayOf(1, camX, camY),
                timeoutMs = 2200,
            )
            if (res.isOk) {
                onLog("TouchAF(1) set ($camX, $camY)${if (isRecording) " [REC]" else ""}")
                return true
            }
            onLog("TouchAF(1) -> ${CanonEosConstants.responseCodeLabel(res.responseCode)}")
        }

        // Secondary / older-DSLR path: SetLiveAfFrame (0x915A) with 28-byte sensor frame payload
        if (runtimeCaps.supportsLiveAfFrameOpcode) {
            val framePayload = PtpProtocol.encodeLiveAfFramePayload(centerX = camX, centerY = camY)
            val frameRes = transport.transact(
                opCode = CanonEosConstants.OC_EOS_SET_LV_AF_FRAME,
                dataOut = framePayload,
                timeoutMs = 2200,
            )
            if (frameRes.isOk) {
                onLog("SetLiveAfFrame set ($camX, $camY)")
                return true
            }
            onLog("SetLiveAfFrame -> ${CanonEosConstants.responseCodeLabel(frameRes.responseCode)}")
        }
        return false
    }

    suspend fun driveLensDetailed(stepCode: Int, quiet: Boolean = false): Int {
        val res = transport.transact(CanonEosConstants.OC_EOS_DRIVE_LENS, intArrayOf(stepCode), timeoutMs = 2000)
        if (!res.isOk) {
            onLog("DriveLens 0x${stepCode.toString(16)} -> ${CanonEosConstants.responseCodeLabel(res.responseCode)}")
        } else if (!quiet) {
            onLog("DriveLens 0x${stepCode.toString(16)}")
        }
        return res.responseCode
    }

    suspend fun driveLens(stepCode: Int): Boolean =
        driveLensDetailed(stepCode, quiet = false) == CanonEosConstants.RC_OK

    suspend fun setLiveViewZoom(
        zoomFactor: Int,
        focusNormX: Float = 0.5f,
        focusNormY: Float = 0.5f,
    ): Boolean {
        // Canon EVF Zoom: 1 = 1x, 5 = 5x, 10 = 10x
        val code = when {
            zoomFactor >= 10 -> 10
            zoomFactor >= 5 -> 5
            else -> 1
        }
        var opRes = transport.transact(CanonEosConstants.OC_EOS_SET_LV_ZOOM, intArrayOf(code), timeoutMs = 2000)
        if (opRes.responseCode == CanonEosConstants.RC_DEVICE_BUSY) {
            recoverFromBusy()
            opRes = transport.transact(CanonEosConstants.OC_EOS_SET_LV_ZOOM, intArrayOf(code), timeoutMs = 2000)
        }
        val hwOk = if (opRes.isOk) {
            true
        } else {
            val propRes = setPropertyDetailed(CanonEosConstants.DPC_EOS_EVF_ZOOM, code, reUnlockAfter = true)
            propRes.ok
        }
        if (hwOk) {
            if (code > 1) {
                val sensorW = runtimeCaps.sensorWidthUnits.coerceAtLeast(1000).toFloat()
                val sensorH = runtimeCaps.sensorHeightUnits.coerceAtLeast(1000).toFloat()
                val camX = (focusNormX.coerceIn(0.08f, 0.92f) * sensorW).toInt()
                val camY = (focusNormY.coerceIn(0.08f, 0.92f) * sensorH).toInt()
                transport.transact(
                    CanonEosConstants.OC_EOS_SET_LV_ZOOM_POS,
                    intArrayOf(camX, camY),
                    timeoutMs = 1500,
                )
            }
            onLog("LiveView HW Zoom ${code}x active")
        } else {
            onLog("LiveView HW Zoom ${code}x rejected (${CanonEosConstants.responseCodeLabel(opRes.responseCode)}) — using monitor MAG")
        }
        return hwOk
    }

    suspend fun setMovieMode(enabled: Boolean): Boolean {
        val op = if (enabled) CanonEosConstants.OC_EOS_MOVIE_SELECT_SW_ON else CanonEosConstants.OC_EOS_MOVIE_SELECT_SW_OFF
        var res = transport.transact(op, timeoutMs = 2500)
        if (res.responseCode == CanonEosConstants.RC_DEVICE_BUSY) {
            recoverFromBusy()
            res = transport.transact(op, timeoutMs = 2500)
        }
        onLog("Switch mode -> ${if (enabled) "VIDEO" else "PHOTO"} (${CanonEosConstants.responseCodeLabel(res.responseCode)})")
        delay(120L)
        drainEventQueue(maxPages = 3)
        return res.isOk
    }

    suspend fun setMovieRecording(recording: Boolean): Boolean {
        // On EOS RP in Movie mode, DPC_EOS_RECORD_STATE (0xD1B8) starts/stops recording cleanly,
        // while OC_EOS_MOVIE_SELECT_SW_ON/OFF fails (sw=false) because the body is already in Movie mode.
        val rec = setProperty(
            CanonEosConstants.DPC_EOS_RECORD_STATE,
            if (recording) 4 else 0,
            allowBusyRecovery = false,
        )
        var swOk = false
        if (!rec) {
            val op = if (recording) CanonEosConstants.OC_EOS_MOVIE_SELECT_SW_ON else CanonEosConstants.OC_EOS_MOVIE_SELECT_SW_OFF
            swOk = transport.transact(op, timeoutMs = 2500).isOk
        }
        if (runtimeCaps.supportsUiLock) {
            withContext(NonCancellable) {
                transport.transact(CanonEosConstants.OC_EOS_UI_UNLOCK, timeoutMs = 1200)
            }
        }
        onLog("Movie record ${if (recording) "START" else "STOP"} (state=$rec, sw=$swOk)")
        return rec || swOk
    }

    suspend fun keepAlive() {
        if (runtimeCaps.supportsKeepAlive) {
            transport.transact(CanonEosConstants.OC_EOS_KEEP_DEVICE_ON, timeoutMs = 1500)
        }
    }

    suspend fun fetchCardMedia(maxItems: Int = 60): List<CameraGalleryItem> {
        val storagesRes = transport.transact(CanonEosConstants.OC_GET_STORAGE_IDS, timeoutMs = 3000)
        if (!storagesRes.isOk) return emptyList()
        val storageIds = PtpProtocol.decodeUint32Array(storagesRes.data)
        if (storageIds.isEmpty()) return emptyList()

        val items = mutableListOf<CameraGalleryItem>()
        for (storageId in storageIds) {
            val handlesRes = transport.transact(
                CanonEosConstants.OC_GET_OBJECT_HANDLES,
                intArrayOf(storageId, 0, 0),
                timeoutMs = 5000,
            )
            if (!handlesRes.isOk) continue
            val handles = PtpProtocol.decodeUint32Array(handlesRes.data).reversed().take(maxItems)
            for (handle in handles) {
                val infoRes = transport.transact(
                    CanonEosConstants.OC_GET_OBJECT_INFO,
                    intArrayOf(handle),
                    timeoutMs = 2500,
                )
                if (!infoRes.isOk) continue
                val info = PtpProtocol.parseObjectInfo(infoRes.data) ?: continue
                val kind = when (info.objectFormat) {
                    CanonEosConstants.OF_EXIF_JPEG -> MediaKind.JPEG
                    CanonEosConstants.OF_CR2_OR_CR3_RAW -> MediaKind.RAW
                    CanonEosConstants.OF_MP4_MOVIE, CanonEosConstants.OF_MOV_MOVIE -> MediaKind.VIDEO
                    else -> if (info.filename.endsWith(".CR3", true) || info.filename.endsWith(".CR2", true)) {
                        MediaKind.RAW
                    } else if (info.filename.endsWith(".MP4", true) || info.filename.endsWith(".MOV", true)) {
                        MediaKind.VIDEO
                    } else {
                        MediaKind.JPEG
                    }
                }
                if (info.fileSize > 0L) {
                    items.add(
                        CameraGalleryItem(
                            objectHandle = handle,
                            filename = info.filename.ifBlank { "IMG_${handle and 0xFFFF}" },
                            fileSizeBytes = info.fileSize,
                            width = info.imageWidth,
                            height = info.imageHeight,
                            captureDate = formatPtpDate(info.captureDate),
                            mediaKind = kind,
                        )
                    )
                }
            }
        }
        onLog("Loaded ${items.size} items from SD card")
        return items
    }

    suspend fun fetchThumbnail(objectHandle: Int, logFailures: Boolean = false): Bitmap? {
        var res = transport.transact(CanonEosConstants.OC_GET_THUMB, intArrayOf(objectHandle), timeoutMs = 4000)
        if (res.responseCode == CanonEosConstants.RC_DEVICE_BUSY) {
            delay(80L)
            res = transport.transact(CanonEosConstants.OC_GET_THUMB, intArrayOf(objectHandle), timeoutMs = 4000)
        }
        if (!res.isOk || res.data.size < 4) {
            if (logFailures) onLog("GetThumb(0x${objectHandle.toString(16)}) failed: ${CanonEosConstants.responseCodeLabel(res.responseCode)}")
            return null
        }
        val soi = PtpProtocol.findJpegStart(res.data)
        val jpegBytes = when {
            soi == 0 -> res.data
            soi > 0 -> res.data.copyOfRange(soi, res.data.size)
            else -> return null
        }
        return FrameAnalyzer.decodeJpeg(jpegBytes)
    }

    suspend fun fetchFullObject(objectHandle: Int): ByteArray? {
        val res = transport.transact(CanonEosConstants.OC_GET_OBJECT, intArrayOf(objectHandle), timeoutMs = 20000)
        if (!res.isOk || res.data.isEmpty()) return null
        return res.data
    }

    suspend fun fetchObjectToStream(
        objectHandle: Int,
        outputStream: java.io.OutputStream,
        expectedBytes: Long = 0L,
        onProgress: (Int) -> Unit = {},
    ): Boolean {
        var res = transport.transactStreamTo(
            opCode = CanonEosConstants.OC_GET_OBJECT,
            params = intArrayOf(objectHandle),
            outputStream = outputStream,
            expectedBytes = expectedBytes,
            onProgress = onProgress,
        )
        if (res.responseCode == CanonEosConstants.RC_DEVICE_BUSY) {
            recoverFromBusy()
            res = transport.transactStreamTo(
                opCode = CanonEosConstants.OC_GET_OBJECT,
                params = intArrayOf(objectHandle),
                outputStream = outputStream,
                expectedBytes = expectedBytes,
                onProgress = onProgress,
            )
        }
        if (!res.isOk) {
            onLog("GetObject(0x${objectHandle.toString(16)}) failed: ${CanonEosConstants.responseCodeLabel(res.responseCode)}")
        }
        return res.isOk
    }

    suspend fun acknowledgeTransfer(objectHandle: Int) {
        transport.transact(CanonEosConstants.OC_EOS_TRANSFER_COMPLETE, intArrayOf(objectHandle), timeoutMs = 2000)
    }

    private fun formatPtpDate(raw: String): String {
        // PTP date format: YYYYMMDDTHHMMSS
        if (raw.length < 15 || !raw.contains('T')) return raw
        return "${raw.substring(0, 4)}-${raw.substring(4, 6)}-${raw.substring(6, 8)} ${raw.substring(9, 11)}:${raw.substring(11, 13)}"
    }
}
