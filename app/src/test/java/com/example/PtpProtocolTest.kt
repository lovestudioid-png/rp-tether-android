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

    @Test
    fun liveAfOpcodesAndPayload_matchCanonEosSpec() {
        assertEquals(0x915A, CanonEosConstants.OC_EOS_SET_LV_AF_FRAME)
        assertEquals(0x915B, CanonEosConstants.OC_EOS_TOUCH_AF_POSITION)
        val payload = PtpProtocol.encodeLiveAfFramePayload(centerX = 3000, centerY = 2000)
        assertEquals(28, payload.size)
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1, buf.int)    // count
        assertEquals(0, buf.int)    // reserved
        assertEquals(0, buf.int)    // reserved
        assertEquals(3000, buf.int) // centerX
        assertEquals(2000, buf.int) // centerY
        assertEquals(400, buf.int)  // width
        assertEquals(400, buf.int)  // height
    }

    @Test
    fun uiUnlockAndEmptyAvailList_matchCanonEosSpec() {
        assertEquals(0x911B, CanonEosConstants.OC_EOS_UI_LOCK)
        assertEquals(0x911C, CanonEosConstants.OC_EOS_UI_UNLOCK)
        assertEquals(0x03, CanonEosConstants.EVF_OUTPUT_TFT_AND_PC)

        // EC_EOS_AVAIL_LIST_CHANGED with count == 0 should emit emptyList() to clear stale options
        val buf = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(20)
        buf.putInt(CanonEosConstants.EC_EOS_AVAIL_LIST_CHANGED)
        buf.putInt(CanonEosConstants.DPC_EOS_APERTURE)
        buf.putInt(0) // dataType
        buf.putInt(0) // count == 0

        val batch = PtpProtocol.parseEosEvents(buf.array())
        assertTrue(batch.availableValues.containsKey(CanonEosConstants.DPC_EOS_APERTURE))
        assertEquals(emptyList<Int>(), batch.availableValues[CanonEosConstants.DPC_EOS_APERTURE])
    }

    @Test
    fun extendedSettingsAndWriteErrors_matchCanonEosSpec() {
        assertEquals(0xD110, CanonEosConstants.DPC_EOS_PICTURE_STYLE)
        assertEquals(0xD10A, CanonEosConstants.DPC_EOS_COLOR_TEMP)
        assertEquals(0xD120, CanonEosConstants.DPC_EOS_IMAGE_FORMAT)
        assertEquals(0xD1BE, CanonEosConstants.DPC_EOS_MOVIE_PARAM)
        assertEquals(0xD1BB, CanonEosConstants.DPC_EOS_MOV_SIZE)
        assertEquals(0xD195, CanonEosConstants.DPC_EOS_MOVIE_SOUND)
        assertEquals(0xD10F, CanonEosConstants.DPC_EOS_COLOR_SPACE)
        assertEquals(0xD114, CanonEosConstants.DPC_EOS_AUTO_POWER_OFF)
        assertEquals(0xD138, CanonEosConstants.DPC_EOS_AE_MODE_DIAL)
        assertEquals(0xD178, CanonEosConstants.DPC_EOS_HIGH_ISO_NR)
        assertEquals("Off", CanonEosConstants.formatHighIsoNr(0x03))
        assertEquals("Standard", CanonEosConstants.formatHighIsoNr(0x00))
        assertEquals(0xC1A3, CanonEosConstants.EC_EOS_AF_RESULT)
        assertEquals(0xC195, CanonEosConstants.EC_EOS_RECORDING_TIME)
        assertEquals("Movie", CanonEosConstants.formatShootingMode(0x14))
        assertEquals("A+", CanonEosConstants.formatShootingMode(0x16))
        assertEquals("C1", CanonEosConstants.formatShootingMode(0x07))
        assertEquals("Mode 99", CanonEosConstants.formatShootingMode(0x99))
        assertTrue(
            CanonEosConstants.describeWriteError(
                CanonEosConstants.DPC_EOS_SHUTTER_SPEED,
                CanonEosConstants.RC_DEVICE_BUSY,
                "M",
            ).contains("busy", ignoreCase = true)
        )
        assertTrue(
            CanonEosConstants.describeWriteError(
                CanonEosConstants.DPC_EOS_SHUTTER_SPEED,
                CanonEosConstants.RC_INVALID_PARAMETER,
                "Movie",
            ).contains("Movie", ignoreCase = true)
        )
    }

    @Test
    fun videoModeDetectionAndTabs_separatePhotoAndVideo() {
        assertEquals(false, CanonEosConstants.isVideoShootingMode(0x03)) // M (Photo)
        assertEquals(false, CanonEosConstants.isVideoShootingMode(0x02)) // Av
        assertEquals(false, CanonEosConstants.isVideoShootingMode(0x16)) // A+ (Scene Intel. Auto — NOT video!)
        assertEquals(false, CanonEosConstants.isVideoShootingMode(0x19)) // Unverified scene code — NOT video!
        assertEquals(true, CanonEosConstants.isVideoShootingMode(0x14))  // Movie

        val photoTabs = com.example.model.QuickSettingsTab.tabsFor(isVideoMode = false)
        assertTrue(photoTabs.contains(com.example.model.QuickSettingsTab.PHOTO))
        assertEquals(false, photoTabs.contains(com.example.model.QuickSettingsTab.VIDEO))

        val videoTabs = com.example.model.QuickSettingsTab.tabsFor(isVideoMode = true)
        assertTrue(videoTabs.contains(com.example.model.QuickSettingsTab.VIDEO))
        assertEquals(false, videoTabs.contains(com.example.model.QuickSettingsTab.PHOTO))
    }

    @Test
    fun eosRpDialTracker_tracksFullClockwiseRotationFromManual() {
        val tracker = com.example.usb.EosRpDialTracker()
        // Exact sequence matching the physical EOS RP top dial clockwise starting at M
        // Real verified Canon EOS RP 0xD105 / 0xD138 codes from libgphoto2
        val expected = listOf(
            0x03 to com.example.usb.EosRpDialMode.M,
            0x04 to com.example.usb.EosRpDialMode.B,
            0x07 to com.example.usb.EosRpDialMode.C1,
            0x10 to com.example.usb.EosRpDialMode.C2,
            0x11 to com.example.usb.EosRpDialMode.C3,
            0x14 to com.example.usb.EosRpDialMode.MOVIE,
            0x19 to com.example.usb.EosRpDialMode.SCN,
            0x16 to com.example.usb.EosRpDialMode.A_PLUS,
            0x37 to com.example.usb.EosRpDialMode.FV,
            0x00 to com.example.usb.EosRpDialMode.P,
            0x01 to com.example.usb.EosRpDialMode.TV,
            0x02 to com.example.usb.EosRpDialMode.AV,
            0x03 to com.example.usb.EosRpDialMode.M,
        )
        expected.forEach { (rawCode, expectedMode) ->
            val res = tracker.onModeEvent(rawCode)
            assertEquals("raw 0x${rawCode.toString(16)}", expectedMode, res.currentMode)
        }

        // Turning back to learned Movie code should switch immediately to Video
        val backToMovie = tracker.onModeEvent(0x14)
        assertEquals(com.example.usb.EosRpDialMode.MOVIE, backToMovie.currentMode)
        assertTrue(backToMovie.currentMode.isVideo)

        // Turning to A+ (0x16) should switch back to Photo (NOT Video!)
        val backToAPlus = tracker.onModeEvent(0x16)
        assertEquals(com.example.usb.EosRpDialMode.A_PLUS, backToAPlus.currentMode)
        assertEquals(false, backToAPlus.currentMode.isVideo)

        // Persistence round-trip + poisoned stale map recovery
        val encoded = tracker.exportPersistedMap()
        val restored = com.example.usb.EosRpDialTracker()
        restored.loadPersistedMap(encoded)
        assertEquals(com.example.usb.EosRpDialMode.FV, restored.onModeEvent(0x37).currentMode)
        assertEquals(com.example.usb.EosRpDialMode.SCN, restored.onModeEvent(0x19).currentMode)

        // Even if a prior v1.0.0 session saved wrong guesses for known Canon codes, authoritative codes win
        val poisoned = com.example.usb.EosRpDialTracker()
        poisoned.loadPersistedMap("20=M,22=MOVIE,55=C1,3=SCN")
        assertEquals(com.example.usb.EosRpDialMode.MOVIE, poisoned.onModeEvent(0x14).currentMode)
        assertEquals(com.example.usb.EosRpDialMode.A_PLUS, poisoned.onModeEvent(0x16).currentMode)
        assertEquals(com.example.usb.EosRpDialMode.FV, poisoned.onModeEvent(0x37).currentMode)
        assertEquals(com.example.usb.EosRpDialMode.M, poisoned.onModeEvent(0x03).currentMode)
    }

    @Test
    fun eosRpDialTracker_tracksCounterClockwiseFromManual() {
        val tracker = com.example.usb.EosRpDialTracker()
        assertEquals(com.example.usb.EosRpDialMode.M, tracker.onModeEvent(0x03).currentMode)
        val av = tracker.onModeEvent(0x02) // CCW 1 notch to Av
        assertEquals(com.example.usb.EosRpDialMode.AV, av.currentMode)
        assertEquals(false, av.directionCw)
        val tv = tracker.onModeEvent(0x01)
        assertEquals(com.example.usb.EosRpDialMode.TV, tv.currentMode)
        val p = tracker.onModeEvent(0x00)
        assertEquals(com.example.usb.EosRpDialMode.P, p.currentMode)
        // Next unseen code continues CCW to Fv
        val fv = tracker.onModeEvent(0x37)
        assertEquals(com.example.usb.EosRpDialMode.FV, fv.currentMode)
    }

    @Test
    fun eosRpCapabilities_enforcesModeLocksAndFiltersUnsupportedOptions() {
        // Silent drive mode removed (not a drive mode on EOS RP)
        assertEquals(false, CanonEosConstants.DRIVE_MODE_OPTIONS.any { it.code == 0x07 })

        // M mode with manual ISO: EV locked; with Auto ISO (0x00): EV enabled
        val mManual = com.example.usb.EosRpCapabilities.forParams(
            com.example.model.CameraParameters(dialMode = com.example.usb.EosRpDialMode.M, isoCode = 0x58)
        )
        assertTrue(mManual.aperture.enabled)
        assertTrue(mManual.shutter.enabled)
        assertEquals(false, mManual.exposureComp.enabled)
        assertTrue(mManual.canCaptureStill)
        assertEquals(false, mManual.canRecordCameraMovie)

        val mAutoIso = com.example.usb.EosRpCapabilities.forParams(
            com.example.model.CameraParameters(dialMode = com.example.usb.EosRpDialMode.M, isoCode = 0x00)
        )
        assertTrue(mAutoIso.exposureComp.enabled)

        // Av locks shutter; Tv locks aperture; P locks both
        val av = com.example.usb.EosRpCapabilities.forParams(
            com.example.model.CameraParameters(dialMode = com.example.usb.EosRpDialMode.AV)
        )
        assertTrue(av.aperture.enabled)
        assertEquals(false, av.shutter.enabled)

        val tv = com.example.usb.EosRpCapabilities.forParams(
            com.example.model.CameraParameters(dialMode = com.example.usb.EosRpDialMode.TV)
        )
        assertEquals(false, tv.aperture.enabled)
        assertTrue(tv.shutter.enabled)

        val pMode = com.example.usb.EosRpCapabilities.forParams(
            com.example.model.CameraParameters(dialMode = com.example.usb.EosRpDialMode.P)
        )
        assertEquals(false, pMode.aperture.enabled)
        assertEquals(false, pMode.shutter.enabled)
        assertTrue(pMode.exposureComp.enabled)

        // Bulb locks shutter to Bulb only & disables EV/Metering
        val bulb = com.example.usb.EosRpCapabilities.forParams(
            com.example.model.CameraParameters(dialMode = com.example.usb.EosRpDialMode.B)
        )
        assertEquals(false, bulb.shutter.enabled)
        assertEquals(false, bulb.meteringMode.enabled)
        val bulbShutters = com.example.usb.EosRpCapabilities.filterShuttersForMode(
            com.example.usb.EosRpDialMode.B, CanonEosConstants.SHUTTER_OPTIONS
        )
        assertEquals(listOf(0x0C), bulbShutters.map { it.code })

        // A+ auto-locks exposure, WB, Picture Style, Color Space, DoF preview
        val aPlus = com.example.usb.EosRpCapabilities.forParams(
            com.example.model.CameraParameters(dialMode = com.example.usb.EosRpDialMode.A_PLUS)
        )
        assertEquals(false, aPlus.aperture.enabled)
        assertEquals(false, aPlus.whiteBalance.enabled)
        assertEquals(false, aPlus.pictureStyle.enabled)
        assertEquals(false, aPlus.dofPreview.enabled)
        assertTrue(aPlus.imageFormat.enabled)

        // Movie disables still-only controls and filters shutter >= 1/30 & removes One-Shot AF
        val movie = com.example.usb.EosRpCapabilities.forParams(
            com.example.model.CameraParameters(dialMode = com.example.usb.EosRpDialMode.MOVIE)
        )
        assertTrue(movie.movieParam.enabled)
        assertTrue(movie.canRecordCameraMovie)
        assertEquals(false, movie.canCaptureStill)
        assertEquals(false, movie.canUseHardwareEvfZoom)
        assertEquals(false, movie.supportsRemoteModeSwitch)
        assertEquals(false, movie.imageFormat.enabled)
        assertEquals(false, movie.aspectRatio.enabled)
        assertEquals(false, movie.colorSpace.enabled)
        assertEquals(false, movie.driveMode.enabled)
        assertEquals(false, movie.dofPreview.enabled)

        val movieShutters = com.example.usb.EosRpCapabilities.filterShuttersForMode(
            com.example.usb.EosRpDialMode.MOVIE, CanonEosConstants.SHUTTER_OPTIONS
        )
        assertEquals(false, movieShutters.any { it.code < 0x60 })
        val movieAf = com.example.usb.EosRpCapabilities.filterAfModesForMode(
            com.example.usb.EosRpDialMode.MOVIE, CanonEosConstants.AF_MODE_OPTIONS
        )
        assertEquals(false, movieAf.any { it.code == 0x00 })
    }

    @Test
    fun parseEosEvents_decodesMovieParam4StructAndRoundTripsPayload() {
        // Real EOS RP PAL MovieParam4 (0xD1CD) 36-byte entries:
        // Entry 0: 4K 25p IPB; Entry 1: 1080 50p IPB
        val entry0 = intArrayOf(0x24, 0, 5, 2500, 12, 0, 3, 1, 0)
        val entry1 = intArrayOf(0x24, 0, 0, 5000, 24, 0, 3, 1, 0)
        val availRecSize = 20 + (entry0.size + entry1.size) * 4

        // Real EOS RP current value (44 bytes = 0x2C): 1080 25p IPB with tail (0, 0)
        val cur = intArrayOf(0x2C, 0, 0, 2500, 12, 0, 3, 1, 0, 0, 0)
        val propRecSize = 12 + cur.size * 4

        val buf = ByteBuffer.allocate(availRecSize + propRecSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(availRecSize)
        buf.putInt(CanonEosConstants.EC_EOS_AVAIL_LIST_CHANGED)
        buf.putInt(CanonEosConstants.DPC_EOS_MOVIE_PARAM4)
        buf.putInt(0x03) // dataType
        buf.putInt(2)    // count
        entry0.forEach { buf.putInt(it) }
        entry1.forEach { buf.putInt(it) }

        buf.putInt(propRecSize)
        buf.putInt(CanonEosConstants.EC_EOS_PROP_VALUE_CHANGED)
        buf.putInt(CanonEosConstants.DPC_EOS_MOVIE_PARAM4)
        cur.forEach { buf.putInt(it) }

        val batch = PtpProtocol.parseEosEvents(buf.array())
        val opts = batch.movieParam4Options
        assertNotNull(opts)
        assertEquals(2, opts!!.size)
        assertEquals("4K 25p", opts[0].label)
        assertEquals("1080 50p", opts[1].label)
        // Must NOT leak raw struct words into legacy availableValues[0xD1CD]
        assertEquals(null, batch.availableValues[CanonEosConstants.DPC_EOS_MOVIE_PARAM4])

        val current = batch.movieParam4Current
        assertNotNull(current)
        assertEquals("1080 25p", current!!.label)
        assertArrayEquals(intArrayOf(0, 0), batch.movieParam4Tail)

        // Encoded write payload must be 52 bytes total: [52][0xD1CD][0x2C][w1..w8][tail0][tail1]
        val writePayload = PtpProtocol.encodeMovieParam4Payload(opts[0], tail0 = 0, tail1 = 0)
        assertEquals(52, writePayload.size)
        val wBuf = ByteBuffer.wrap(writePayload).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(52, wBuf.int)
        assertEquals(CanonEosConstants.DPC_EOS_MOVIE_PARAM4, wBuf.int)
        assertEquals(0x2C, wBuf.int)
        assertEquals(0, wBuf.int)
        assertEquals(5, wBuf.int)
        assertEquals(2500, wBuf.int)
        assertEquals(12, wBuf.int)
        assertEquals(0, wBuf.int)
        assertEquals(3, wBuf.int)
        assertEquals(1, wBuf.int)
        assertEquals(0, wBuf.int)
        assertEquals(0, wBuf.int)
        assertEquals(0, wBuf.int)

        val availDump = batch.rawAvailDumps[CanonEosConstants.DPC_EOS_MOVIE_PARAM4]
        assertNotNull(availDump)
        assertTrue(availDump!!.contains("cnt=2"))
        assertTrue(availDump.contains("C4 09 00 00"))
    }

    @Test
    fun eosImageFormat_packAndUnpack_roundTripsSingleAndDualFormats() {
        // Real EOS RP L Fine (0x03FF) from EC_EOS_PROP_VALUE_CHANGED
        val lFinePayload = PtpProtocol.encodeEosImageFormatPayload(CanonEosConstants.DPC_EOS_IMAGE_FORMAT, 0x03FF)
        assertEquals(28, lFinePayload.size) // 8 header + 4 n + 16 slot1
        val unpackedLFine = PtpProtocol.unpackEosImageFormat(lFinePayload, 8, lFinePayload.size - 8)
        assertNotNull(unpackedLFine)
        assertEquals(0x03FF, unpackedLFine!!.first)

        // C-RAW (0x0BFF)
        val cRawPayload = PtpProtocol.encodeEosImageFormatPayload(CanonEosConstants.DPC_EOS_IMAGE_FORMAT, 0x0BFF)
        assertEquals(28, cRawPayload.size)
        assertEquals(0x0BFF, PtpProtocol.unpackEosImageFormat(cRawPayload, 8, cRawPayload.size - 8)?.first)

        // RAW + L Fine (0x0C03)
        val rawPlusLP = PtpProtocol.encodeEosImageFormatPayload(CanonEosConstants.DPC_EOS_IMAGE_FORMAT, 0x0C03)
        assertEquals(44, rawPlusLP.size) // 8 header + 4 n + 16 slot1 + 16 slot2
        assertEquals(0x0C03, PtpProtocol.unpackEosImageFormat(rawPlusLP, 8, rawPlusLP.size - 8)?.first)
    }
}
