package com.example

import com.example.data.MonitorPreferencesRepository
import com.example.model.CameraParameters
import com.example.usb.CanonCameraProfiles
import com.example.usb.CanonDialRings
import com.example.usb.CanonEosConstants
import com.example.usb.EosRpCapabilities
import com.example.usb.EosRpDialMode
import com.example.usb.EosRpDialTracker
import com.example.usb.PtpProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class CanonCameraProfilesTest {

    @Test
    fun allProfiles_haveUniqueIdsAndNoDuplicateUsbPids() {
        val ids = mutableSetOf<String>()
        val pids = mutableMapOf<Int, String>()
        for (profile in CanonCameraProfiles.ALL_PROFILES) {
            assertTrue("Duplicate profile id: ${profile.id}", ids.add(profile.id))
            for (pid in profile.knownPids) {
                val existing = pids.put(pid, profile.id)
                assertEquals(
                    "Duplicate PID 0x${pid.toString(16)} between $existing and ${profile.id}",
                    null,
                    existing,
                )
            }
        }
    }

    @Test
    fun detect_resolvesPrefixCollisionsAndFallbacksAccurately() {
        val canonVid = CanonEosConstants.CANON_VENDOR_ID
        val cases = listOf(
            "Canon EOS R5 Mark II" to CanonCameraProfiles.EOS_R5_MARK_II.id,
            "Canon EOS R5 C" to CanonCameraProfiles.EOS_R5_C.id,
            "Canon EOS R5" to CanonCameraProfiles.EOS_R5.id,
            "Canon EOS R6 Mark II" to CanonCameraProfiles.EOS_R6_MARK_II.id,
            "Canon EOS R6" to CanonCameraProfiles.EOS_R6.id,
            "Canon EOS R1" to CanonCameraProfiles.EOS_R1.id,
            "Canon EOS R10" to CanonCameraProfiles.EOS_R10.id,
            "Canon EOS R100" to CanonCameraProfiles.EOS_R100.id,
            "Canon EOS R50 V" to CanonCameraProfiles.EOS_R50_V.id,
            "Canon EOS R50" to CanonCameraProfiles.EOS_R50.id,
            "Canon EOS R60 Future" to CanonCameraProfiles.GENERIC_CANON.id,
            "Canon EOS RP" to CanonCameraProfiles.EOS_RP.id,
            "Canon EOS R" to CanonCameraProfiles.EOS_R.id,
            "Canon EOS M50 Mark II" to CanonCameraProfiles.EOS_M50_MK2.id,
            "Canon EOS M50" to CanonCameraProfiles.EOS_M50.id,
            "Canon EOS 6D Mark II" to CanonCameraProfiles.EOS_6D_MK2.id,
            "Canon EOS 6D" to CanonCameraProfiles.EOS_6D.id,
            "Canon EOS 5D Mark IV" to CanonCameraProfiles.EOS_5D_MK4.id,
            "Canon EOS 5DS R" to CanonCameraProfiles.EOS_5DS_R.id,
            "Canon EOS 90D" to CanonCameraProfiles.EOS_90D.id,
            "Canon EOS Rebel T7" to CanonCameraProfiles.EOS_REBEL_BASIC.id,
            "Canon EOS R99 Future" to CanonCameraProfiles.GENERIC_CANON.id,
        )

        for ((modelName, expectedId) in cases) {
            val detected = CanonCameraProfiles.detect(
                vendorId = canonVid,
                productId = 0xFFFF,
                usbProductName = modelName,
                ptpModelName = modelName,
            )
            assertEquals("Mismatch for '$modelName'", expectedId, detected.id)
        }

        // USB PID detection for known EOS R & EOS RP bodies (including 0x32E2 alternate RP PID)
        assertEquals(
            CanonCameraProfiles.EOS_RP.id,
            CanonCameraProfiles.detectByUsb(canonVid, CanonEosConstants.CANON_EOS_RP_PRODUCT_ID, null).id,
        )
        assertEquals(
            CanonCameraProfiles.EOS_RP.id,
            CanonCameraProfiles.detectByUsb(canonVid, CanonEosConstants.CANON_EOS_RP_PRODUCT_ID_ALT, null).id,
        )
        assertEquals(
            CanonCameraProfiles.EOS_REBEL_DIGIC8.id,
            CanonCameraProfiles.detectByUsb(canonVid, CanonEosConstants.CANON_EOS_RP_PRODUCT_ID_ALT, "Canon EOS Rebel SL3").id,
        )
        assertEquals(
            CanonCameraProfiles.EOS_R.id,
            CanonCameraProfiles.detectByUsb(canonVid, 0x32D4, null).id,
        )

        // Non-Canon VID falls back to GENERIC_PTP
        assertEquals(
            CanonCameraProfiles.GENERIC_PTP.id,
            CanonCameraProfiles.detectByUsb(0x054C, 0x0001, "Alpha Camera").id,
        )
        assertEquals(
            CanonCameraProfiles.GENERIC_PTP.id,
            CanonCameraProfiles.detect(0x054C, 0x0001, "Alpha Camera", "Alpha 7 IV").id,
        )
    }

    @Test
    fun parseDeviceInfoAndRefine_handlesPopulatedAndEmptyVendorRanges() {
        val raw = buildDeviceInfoPayload(
            manufacturer = "Canon Inc.",
            model = "Canon EOS R5",
            deviceVersion = "3-1.9.0",
            serialNumber = "1234567890",
            ops = intArrayOf(
                0x1001,
                CanonEosConstants.OC_EOS_SET_LV_AF_FRAME,
                CanonEosConstants.OC_EOS_SET_LV_ZOOM,
                CanonEosConstants.OC_EOS_KEEP_DEVICE_ON,
                // Deliberately omit OC_EOS_TOUCH_AF_POSITION, OC_EOS_MOVIE_SELECT_SW_ON/OFF,
                // OC_EOS_UI_LOCK/UNLOCK, OC_EOS_DRIVE_LENS
            ),
            events = intArrayOf(0x4001, 0xC189),
            props = intArrayOf(
                CanonEosConstants.DPC_EOS_APERTURE,
                CanonEosConstants.DPC_EOS_SHUTTER_SPEED,
                // Deliberately omit DPC_EOS_COLOR_TEMP & DPC_EOS_EVF_COLOR_TEMP
            ),
        )

        val parsed = PtpProtocol.parseDeviceInfo(raw)
        assertNotNull(parsed)
        assertEquals("Canon EOS R5", parsed!!.model)
        assertTrue(CanonEosConstants.OC_EOS_SET_LV_AF_FRAME in parsed.operationsSupported)
        assertTrue(0xC189 in parsed.eventsSupported)
        assertTrue(CanonEosConstants.DPC_EOS_APERTURE in parsed.devicePropertiesSupported)

        // When vendor ranges are populated, missing opcodes/props refine capabilities downward
        val refined = CanonCameraProfiles.refineWithDeviceInfo(CanonCameraProfiles.EOS_R5, parsed)
        assertTrue(refined.detectedFromDeviceInfo)
        assertFalse(refined.supportsTouchAfOpcode)
        assertTrue(refined.supportsLiveAfFrameOpcode)
        assertTrue(refined.supportsHardwareEvfZoom)
        assertTrue(refined.supportsMovieHardwareEvfZoom)
        assertFalse(refined.supportsDriveLens)
        assertFalse(refined.supportsRemoteMovieSwitch)
        assertFalse(refined.supportsUiLock)
        assertTrue(refined.supportsKeepAlive)
        assertFalse(refined.supportsKelvinWb)
        assertTrue(refined.optimizationSummary.contains("No Kelvin"))
        assertTrue(refined.optimizationSummary.contains("AF Frame"))

        // When DeviceInfo omits vendor ranges entirely, profile defaults are preserved
        val minimalRaw = buildDeviceInfoPayload(
            manufacturer = "Canon Inc.",
            model = "Canon EOS R5",
            deviceVersion = "3-1.9.0",
            serialNumber = "1234567890",
            ops = intArrayOf(0x1001, 0x1002),
            events = intArrayOf(0x4001),
            props = intArrayOf(0x5001),
        )
        val minimalParsed = PtpProtocol.parseDeviceInfo(minimalRaw)
        assertNotNull(minimalParsed)
        val preserved = CanonCameraProfiles.refineWithDeviceInfo(CanonCameraProfiles.EOS_R5, minimalParsed)
        assertTrue(preserved.supportsTouchAfOpcode)
        assertTrue(preserved.supportsRemoteMovieSwitch)
        assertTrue(preserved.supportsKelvinWb)
        assertTrue(preserved.supportsUiLock)
        assertTrue(preserved.supportsKeepAlive)
    }

    @Test
    fun capabilitiesAndFilters_reflectR5RpAndRebelDifferences() {
        val r5Caps = CanonCameraProfiles.refineWithDeviceInfo(CanonCameraProfiles.EOS_R5, null)
        val rpCaps = CanonCameraProfiles.refineWithDeviceInfo(CanonCameraProfiles.EOS_RP, null)
        val rebelCaps = CanonCameraProfiles.refineWithDeviceInfo(CanonCameraProfiles.EOS_REBEL_BASIC, null)

        // EOS R5 in Movie mode: Kelvin WB, Remote Movie SW, Movie HW EVF zoom, 1/8000, ISO 102400, C-RAW
        val r5Movie = EosRpCapabilities.forParamsAndCaps(
            CameraParameters(dialMode = EosRpDialMode.MOVIE),
            r5Caps,
        )
        assertTrue(r5Movie.colorTempKelvin.enabled)
        assertTrue(r5Movie.supportsRemoteModeSwitch)
        assertTrue(r5Movie.canUseHardwareEvfZoom)

        val r5Shutters = EosRpCapabilities.filterShuttersForModeAndCaps(
            EosRpDialMode.M,
            CanonEosConstants.SHUTTER_OPTIONS,
            r5Caps,
        )
        assertTrue(r5Shutters.any { it.code == 0xA0 }) // 1/8000
        assertFalse(r5Shutters.any { it.code == 0xA8 }) // 1/16000 excluded on R5

        val r5Isos = EosRpCapabilities.filterIsosForCaps(CanonEosConstants.ISO_OPTIONS, r5Caps)
        assertTrue(r5Isos.any { it.code == 0x00 }) // Auto always kept
        assertTrue(r5Isos.any { it.code == 0xA0 }) // 102400
        assertFalse(r5Isos.any { it.code == 0xA8 }) // 204800

        val r5Formats = EosRpCapabilities.filterImageFormatsForCaps(
            CanonEosConstants.IMAGE_FORMAT_OPTIONS,
            r5Caps,
        )
        assertTrue(r5Formats.any { it.label.contains("C-RAW") })

        // EOS RP in Movie mode: physical dial, no Movie HW EVF zoom, 1/4000 max
        val rpMovie = EosRpCapabilities.forParamsAndCaps(
            CameraParameters(dialMode = EosRpDialMode.MOVIE),
            rpCaps,
        )
        assertFalse(rpMovie.supportsRemoteModeSwitch)
        assertFalse(rpMovie.canUseHardwareEvfZoom)
        assertTrue(rpMovie.colorTempKelvin.enabled)

        val rpShutters = EosRpCapabilities.filterShuttersForModeAndCaps(
            EosRpDialMode.M,
            CanonEosConstants.SHUTTER_OPTIONS,
            rpCaps,
        )
        assertTrue(rpShutters.any { it.code == 0x98 }) // 1/4000
        assertFalse(rpShutters.any { it.code == 0xA0 }) // 1/8000

        // EOS Rebel Basic: 1/4000, ISO 12800, no C-RAW, no Kelvin WB, AF frame fallback
        val rebelM = EosRpCapabilities.forParamsAndCaps(
            CameraParameters(dialMode = EosRpDialMode.M),
            rebelCaps,
        )
        assertFalse(rebelM.colorTempKelvin.enabled)
        assertFalse(rebelM.supportsRemoteModeSwitch)
        assertFalse(rebelCaps.supportsTouchAfOpcode)

        val rebelIsos = EosRpCapabilities.filterIsosForCaps(CanonEosConstants.ISO_OPTIONS, rebelCaps)
        assertTrue(rebelIsos.any { it.code == 0x00 })
        assertTrue(rebelIsos.any { it.code == 0x80 }) // 12800
        assertFalse(rebelIsos.any { it.code == 0x88 }) // 25600

        val rebelFormats = EosRpCapabilities.filterImageFormatsForCaps(
            CanonEosConstants.IMAGE_FORMAT_OPTIONS,
            rebelCaps,
        )
        assertFalse(rebelFormats.any { it.label.contains("C-RAW") })
    }

    @Test
    fun dialTracker_stepsCustomRingsAndClearsStaleMapsOnCameraSwitch() {
        val tracker = EosRpDialTracker()
        tracker.setDialRing(CanonDialRings.EOS_REBEL)
        assertEquals(CanonDialRings.EOS_REBEL, tracker.currentDialRing())

        // Authoritative Canon codes map directly regardless of ring order
        assertEquals(EosRpDialMode.M, tracker.onModeEvent(0x03).currentMode)
        assertEquals(EosRpDialMode.AV, tracker.onModeEvent(0x02).currentMode)
        assertEquals(EosRpDialMode.TV, tracker.onModeEvent(0x01).currentMode)
        assertEquals(EosRpDialMode.P, tracker.onModeEvent(0x00).currentMode)
        assertEquals(EosRpDialMode.A_PLUS, tracker.onModeEvent(0x16).currentMode)
        assertEquals(EosRpDialMode.SCN, tracker.onModeEvent(0x19).currentMode)
        assertEquals(EosRpDialMode.MOVIE, tracker.onModeEvent(0x14).currentMode)
        // Unknown code is ignored cleanly instead of jumping randomly
        assertEquals(EosRpDialMode.MOVIE, tracker.onModeEvent(0x99).currentMode)

        // Switching camera to EOS M with empty persisted map must clear previous learned codes
        assertTrue(tracker.learnedCodesSnapshot().isNotEmpty())
        tracker.setDialRing(CanonDialRings.EOS_M)
        tracker.loadPersistedMap("")
        assertTrue(tracker.learnedCodesSnapshot().isEmpty())

        // Authoritative codes still resolve accurately on EOS M ring
        tracker.resetToManual()
        assertEquals(EosRpDialMode.M, tracker.onModeEvent(0x03).currentMode)
        assertEquals(EosRpDialMode.B, tracker.onModeEvent(0x04).currentMode)
        assertEquals(EosRpDialMode.C1, tracker.onModeEvent(0x07).currentMode)
        assertEquals(EosRpDialMode.C2, tracker.onModeEvent(0x10).currentMode)
        assertEquals(EosRpDialMode.MOVIE, tracker.onModeEvent(0x14).currentMode)
    }

    @Test
    fun monitorPreferences_dialMapsEncodeDecodeRoundTrip() {
        val original = linkedMapOf(
            "eos_rp" to "3=M,20=MOVIE,55=FV",
            "eos_r5" to "3=M,22=A_PLUS",
            "eos_rebel_basic" to "80=M,86=MOVIE",
        )
        val encoded = MonitorPreferencesRepository.encodeDialMaps(original)
        val decoded = MonitorPreferencesRepository.decodeDialMaps(encoded)
        assertEquals(original, decoded)

        // Ignores blank keys/values safely
        val messy = linkedMapOf(
            "" to "3=M",
            "eos_rp" to "",
            "eos_r6" to "3=M,20=MOVIE",
        )
        assertEquals(
            mapOf("eos_r6" to "3=M,20=MOVIE"),
            MonitorPreferencesRepository.decodeDialMaps(MonitorPreferencesRepository.encodeDialMaps(messy)),
        )
        assertEquals(emptyMap<String, String>(), MonitorPreferencesRepository.decodeDialMaps("   "))
    }

    private fun buildDeviceInfoPayload(
        manufacturer: String,
        model: String,
        deviceVersion: String,
        serialNumber: String,
        ops: IntArray,
        events: IntArray,
        props: IntArray,
    ): ByteArray {
        val buf = ByteBuffer.allocate(1024).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(100) // standardVersion
        buf.putInt(11)    // vendorExtensionId (Canon)
        buf.putShort(100) // vendorExtensionVersion
        writePtpString(buf, "Canon EOS")
        buf.putShort(0)   // functionalMode
        writeUint16Array(buf, ops)
        writeUint16Array(buf, events)
        writeUint16Array(buf, props)
        writeUint16Array(buf, intArrayOf()) // captureFormats
        writeUint16Array(buf, intArrayOf()) // imageFormats
        writePtpString(buf, manufacturer)
        writePtpString(buf, model)
        writePtpString(buf, deviceVersion)
        writePtpString(buf, serialNumber)
        return buf.array().copyOf(buf.position())
    }

    private fun writeUint16Array(buf: ByteBuffer, values: IntArray) {
        buf.putInt(values.size)
        for (v in values) {
            buf.putShort((v and 0xFFFF).toShort())
        }
    }

    private fun writePtpString(buf: ByteBuffer, text: String) {
        if (text.isEmpty()) {
            buf.put(0)
            return
        }
        buf.put((text.length + 1).toByte())
        for (ch in text) {
            buf.putShort(ch.code.toShort())
        }
        buf.putShort(0) // null terminator
    }
}
