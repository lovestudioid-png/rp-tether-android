package com.example.usb

import android.graphics.Bitmap
import com.example.model.CameraGalleryItem
import com.example.model.MediaKind
import kotlinx.coroutines.delay

/**
 * High-level Canon EOS RP PTP-over-USB controller handling session lifecycle,
 * live view frame streaming, exposure parameter writes, AF/lens drive,
 * shutter release, movie recording, and SD card object browsing.
 */
class CanonCameraController(
    private val transport: CanonUsbTransport,
    private val onLog: (String) -> Unit,
) {
    data class LiveFramePacket(
        val bitmap: Bitmap,
        val jpegSizeBytes: Int,
        val timestampMs: Long,
    )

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

        // 4. Keep camera awake and drain initial state dump
        transport.transact(CanonEosConstants.OC_EOS_KEEP_DEVICE_ON)
        return Result.success(deviceInfo)
    }

    suspend fun closeEosSession() {
        if (!transport.isOpen) return
        try {
            setProperty(CanonEosConstants.DPC_EOS_EVF_OUTPUT_DEVICE, CanonEosConstants.EVF_OUTPUT_TFT)
            transport.transact(CanonEosConstants.OC_EOS_SET_REMOTE_MODE, intArrayOf(0), timeoutMs = 1500)
            transport.transact(CanonEosConstants.OC_CLOSE_SESSION, timeoutMs = 1500)
            onLog("PTP session closed cleanly")
        } catch (_: Exception) {
        }
    }

    suspend fun setLiveViewEnabled(enabled: Boolean): Boolean {
        val output = if (enabled) CanonEosConstants.EVF_OUTPUT_PC else CanonEosConstants.EVF_OUTPUT_TFT
        val evfMode = setProperty(CanonEosConstants.DPC_EOS_EVF_MODE, if (enabled) 1 else 0)
        val res = setProperty(CanonEosConstants.DPC_EOS_EVF_OUTPUT_DEVICE, output)
        onLog("LiveView ${if (enabled) "ON" else "OFF"} (mode=${evfMode}, out=$res)")
        return res
    }

    suspend fun pollEvents(): PtpProtocol.EosEventBatch? {
        val res = transport.transact(CanonEosConstants.OC_EOS_GET_EVENT, timeoutMs = 2000)
        if (!res.isOk || res.data.isEmpty()) return null
        return PtpProtocol.parseEosEvents(res.data)
    }

    suspend fun fetchLiveViewFrame(): LiveFramePacket? {
        val res = transport.transact(
            opCode = CanonEosConstants.OC_EOS_GET_VIEWFINDER_DATA,
            params = intArrayOf(0x00100000),
            timeoutMs = 2500,
        )
        if (res.responseCode == CanonEosConstants.RC_OBJECT_NOT_READY) return null
        if (!res.isOk || res.data.isEmpty()) return null
        val jpegBytes = PtpProtocol.extractLiveViewJpeg(res.data) ?: return null
        val bitmap = FrameAnalyzer.decodeJpeg(jpegBytes) ?: return null
        return LiveFramePacket(bitmap, jpegBytes.size, System.currentTimeMillis())
    }

    suspend fun setProperty(propertyCode: Int, value: Int): Boolean {
        val payload = PtpProtocol.encodeEosPropertyPayload(propertyCode, value)
        val res = transport.transact(
            opCode = CanonEosConstants.OC_EOS_SET_DEVICE_PROP_VALUE_EX,
            dataOut = payload,
            timeoutMs = 2500,
        )
        if (!res.isOk) {
            onLog("SetProp 0x${propertyCode.toString(16)}=0x${value.toString(16)} -> ${CanonEosConstants.responseCodeLabel(res.responseCode)}")
        }
        return res.isOk
    }

    suspend fun halfPressShutter(pressed: Boolean): Boolean {
        val op = if (pressed) CanonEosConstants.OC_EOS_REMOTE_RELEASE_ON else CanonEosConstants.OC_EOS_REMOTE_RELEASE_OFF
        val res = transport.transact(op, intArrayOf(CanonEosConstants.RELEASE_HALF_PRESS), timeoutMs = 2500)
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
        delay(80)
        val fullOn = transport.transact(
            CanonEosConstants.OC_EOS_REMOTE_RELEASE_ON,
            intArrayOf(CanonEosConstants.RELEASE_FULL_PRESS),
            timeoutMs = 3000,
        )
        if (bulbHoldMs > 0L) {
            delay(bulbHoldMs)
        } else {
            delay(60)
        }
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
        if (fullOn.isOk) {
            onLog("Shutter released successfully")
        } else {
            onLog("Shutter release failed: ${CanonEosConstants.responseCodeLabel(fullOn.responseCode)}")
        }
        return fullOn.isOk
    }

    suspend fun doAutoFocus(): Boolean {
        val res = transport.transact(CanonEosConstants.OC_EOS_DO_AF, timeoutMs = 3000)
        return res.isOk
    }

    suspend fun setLiveViewAfPosition(normalizedX: Float, normalizedY: Float): Boolean {
        // Canon EOS RP Live View coordinate space is normalized to camera sensor frame (approx 0..6000 x 0..4000)
        val camX = (normalizedX.coerceIn(0f, 1f) * 6000f).toInt()
        val camY = (normalizedY.coerceIn(0f, 1f) * 4000f).toInt()
        val res = transport.transact(
            CanonEosConstants.OC_EOS_SET_LV_AF_FRAME,
            intArrayOf(camX, camY),
            timeoutMs = 2000,
        )
        if (res.isOk) {
            onLog("AF point set ($camX, $camY)")
        }
        return res.isOk
    }

    suspend fun driveLens(stepCode: Int): Boolean {
        val res = transport.transact(CanonEosConstants.OC_EOS_DRIVE_LENS, intArrayOf(stepCode), timeoutMs = 2000)
        if (res.isOk) onLog("DriveLens 0x${stepCode.toString(16)}")
        return res.isOk
    }

    suspend fun setLiveViewZoom(zoomFactor: Int): Boolean {
        // Canon EVF Zoom: 1 = 1x, 5 = 5x, 10 = 10x
        val code = when {
            zoomFactor >= 10 -> 10
            zoomFactor >= 5 -> 5
            else -> 1
        }
        return setProperty(CanonEosConstants.DPC_EOS_EVF_ZOOM, code)
    }

    suspend fun setMovieRecording(recording: Boolean): Boolean {
        val op = if (recording) CanonEosConstants.OC_EOS_MOVIE_SELECT_SW_ON else CanonEosConstants.OC_EOS_MOVIE_SELECT_SW_OFF
        val sw = transport.transact(op, timeoutMs = 2500)
        val rec = setProperty(CanonEosConstants.DPC_EOS_RECORD_STATE, if (recording) 4 else 0)
        onLog("Movie record ${if (recording) "START" else "STOP"} (sw=${sw.isOk}, state=$rec)")
        return sw.isOk || rec
    }

    suspend fun keepAlive() {
        transport.transact(CanonEosConstants.OC_EOS_KEEP_DEVICE_ON, timeoutMs = 1500)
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

    suspend fun fetchThumbnail(objectHandle: Int): Bitmap? {
        val res = transport.transact(CanonEosConstants.OC_GET_THUMB, intArrayOf(objectHandle), timeoutMs = 4000)
        if (!res.isOk || res.data.isEmpty()) return null
        return FrameAnalyzer.decodeJpeg(res.data)
    }

    suspend fun fetchFullObject(objectHandle: Int): ByteArray? {
        val res = transport.transact(CanonEosConstants.OC_GET_OBJECT, intArrayOf(objectHandle), timeoutMs = 20000)
        if (!res.isOk || res.data.isEmpty()) return null
        return res.data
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
