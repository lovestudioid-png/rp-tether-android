package com.example

import com.example.cinema.CinemaScopes
import com.example.cinema.LutEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class LutAndCinemaTest {

    @Test
    fun parseCube_identity2x2x2_interpolatesMidGrayCorrectly() {
        val cubeText = """
            # Simple identity test LUT
            TITLE "IdentityTest"
            LUT_3D_SIZE 2
            0.0 0.0 0.0
            1.0 0.0 0.0
            0.0 1.0 0.0
            1.0 1.0 0.0
            0.0 0.0 1.0
            1.0 0.0 1.0
            0.0 1.0 1.0
            1.0 1.0 1.0
        """.trimIndent()

        val result = LutEngine.parseCube(ByteArrayInputStream(cubeText.toByteArray()), "fallback")
        assertTrue(result.isSuccess)
        val lut = result.getOrThrow()
        assertEquals("IdentityTest", lut.name)
        assertEquals(2, lut.size)

        val mid = lut.sample(0.5f, 0.5f, 0.5f)
        assertEquals(0.5f, mid[0], 0.001f)
        assertEquals(0.5f, mid[1], 0.001f)
        assertEquals(0.5f, mid[2], 0.001f)
    }

    @Test
    fun parseCube_rejectsMissingSizeOrTruncatedData() {
        val badCube = "TITLE \"Broken\"\n0.0 0.0 0.0\n"
        val result = LutEngine.parseCube(ByteArrayInputStream(badCube.toByteArray()), "bad")
        assertTrue(result.isFailure)
    }

    @Test
    fun builtInCinemaLuts_allConstructSuccessfully() {
        for (lutMeta in LutEngine.BUILT_IN_LUTS) {
            if (lutMeta.id == LutEngine.LUT_NONE_ID) continue
            val cube = LutEngine.getBuiltInLut(lutMeta.id)
            assertNotNull("Expected LUT ${lutMeta.id} to build", cube)
            val sampled = cube!!.sample(0.4f, 0.5f, 0.6f)
            assertTrue(sampled[0] in 0f..1f && sampled[1] in 0f..1f && sampled[2] in 0f..1f)
        }
    }

    @Test
    fun cinemaScopes_timecodeFormatsProperly() {
        assertEquals("00:00:00:00", CinemaScopes.formatTimecode(0, 24))
        assertEquals("00:02:05:00", CinemaScopes.formatTimecode(125, 24))
        assertEquals("01:01:01:00", CinemaScopes.formatTimecode(3661, 24))
    }

    @Test
    fun falseColor_mapsKeyIreZonesDeterministically() {
        val crushed = CinemaScopes.ireToFalseColor(2, 5)
        val gray = CinemaScopes.ireToFalseColor(42, 107)
        val skin = CinemaScopes.ireToFalseColor(58, 148)
        val clipped = CinemaScopes.ireToFalseColor(98, 250)
        assertTrue(crushed != gray && gray != skin && skin != clipped)
    }

    @Test
    fun anamorphicDesqueeze_computesTrueCinemaRatios() {
        assertEquals(1.5f, com.example.cinema.AnamorphicDesqueeze.OFF.outputAspect(1.5f), 0.01f)
        assertEquals(1.995f, com.example.cinema.AnamorphicDesqueeze.X133.outputAspect(1.5f), 0.01f)
        assertEquals(2.40f, com.example.cinema.AnamorphicDesqueeze.X160.outputAspect(1.5f), 0.01f)
        assertEquals(3.00f, com.example.cinema.AnamorphicDesqueeze.X200.outputAspect(1.5f), 0.01f)
        assertEquals(2.36f, com.example.cinema.AnamorphicDesqueeze.X133.outputAspect(16f / 9f), 0.02f)
        assertEquals("2.40:1", com.example.cinema.AnamorphicDesqueeze.X160.aspectLabel(1.5f))
    }

    @Test
    fun proxyVideoMath_alignsToMultiplesOf16AndRespectsDesqueeze() {
        val (w1, h1) = com.example.cinema.ProxyVideoMath.computeEncoderDimensions(960, 640, 1.0f, 1280)
        assertEquals(960, w1)
        assertEquals(640, h1)
        assertEquals(0, w1 % 16)
        assertEquals(0, h1 % 16)

        val (w2, h2) = com.example.cinema.ProxyVideoMath.computeEncoderDimensions(960, 540, 1.5f, 1280)
        assertEquals(1280, w2)
        assertEquals(0, w2 % 16)
        assertEquals(0, h2 % 16)
        assertTrue(w2 > h2 * 2) // de-squeezed wide aspect preserved
    }

    @Test
    fun parseCube_stripsUtf8BomFromHeader() {
        val cubeWithBom = "\uFEFFLUT_3D_SIZE 2\n" +
            "0 0 0\n1 0 0\n0 1 0\n1 1 0\n0 0 1\n1 0 1\n0 1 1\n1 1 1\n"
        val res = LutEngine.parseCube(ByteArrayInputStream(cubeWithBom.toByteArray(Charsets.UTF_8)), "BomLut")
        assertTrue(res.isSuccess)
        assertEquals(2, res.getOrThrow().size)
    }

    @Test
    fun proxyVideoMath_cfr24TimestampsAndBitrateClamp() {
        val t0 = com.example.cinema.ProxyVideoMath.computeCfrTimestampUs(0, 24)
        val t1 = com.example.cinema.ProxyVideoMath.computeCfrTimestampUs(1, 24)
        val t24 = com.example.cinema.ProxyVideoMath.computeCfrTimestampUs(24, 24)
        assertEquals(0L, t0)
        assertEquals(41_666L, t1)
        assertEquals(1_000_000L, t24)

        assertEquals(1, com.example.cinema.ProxyVideoMath.clampAdaptiveBitrateMbps(0))
        assertEquals(2, com.example.cinema.ProxyVideoMath.clampAdaptiveBitrateMbps(2))
        assertEquals(6, com.example.cinema.ProxyVideoMath.clampAdaptiveBitrateMbps(12))
    }

    @Test
    fun scopeSize_cyclesAndScalesMonotonically() {
        val s = com.example.cinema.ScopeSize.SMALL
        val m = s.next()
        val l = m.next()
        val xl = l.next()
        assertEquals(com.example.cinema.ScopeSize.MEDIUM, m)
        assertEquals(com.example.cinema.ScopeSize.LARGE, l)
        assertEquals(com.example.cinema.ScopeSize.XL, xl)
        assertEquals(s, xl.next())
        assertTrue(s.waveWidthDp < m.waveWidthDp && m.waveWidthDp < l.waveWidthDp && l.waveWidthDp < xl.waveWidthDp)
        assertTrue(s.waveHeightDp < m.waveHeightDp && m.waveHeightDp < l.waveHeightDp && l.waveHeightDp < xl.waveHeightDp)
        assertTrue(s.histHeightDp < m.histHeightDp && m.histHeightDp < l.histHeightDp && l.histHeightDp < xl.histHeightDp)
        assertTrue(s.vectorDp < m.vectorDp && m.vectorDp < l.vectorDp && l.vectorDp < xl.vectorDp)
    }

    @Test
    fun gcsvFormatter_buildsValidGyroflowV13HeaderAndScales() {
        val header = com.example.cinema.GcsvFormatter.buildHeader(
            orientation = "YxZ",
            deviceModel = "Pixel 8, Pro",
            note = "Test, clip",
        )
        val lines = header.trimEnd().lines()
        assertEquals("GYROFLOW IMU LOG", lines[0])
        assertEquals("version,1.3", lines[1])
        assertEquals("id,RP_Tether_Pixel_8__Pro", lines[2])
        assertEquals("orientation,YxZ", lines[3])
        assertEquals("note,Test  clip", lines[4])
        assertEquals("tscale,0.000001", lines[5])
        assertEquals("gscale,1.0", lines[6])
        assertEquals("ascale,0.101971621", lines[7])
        assertEquals("t,gx,gy,gz,ax,ay,az", lines[8])
        assertEquals(0.000001, com.example.cinema.GcsvFormatter.TSCALE, 1e-12)
        assertEquals(1.0, com.example.cinema.GcsvFormatter.GSCALE, 1e-12)
        assertEquals(1.0 / 9.80665, com.example.cinema.GcsvFormatter.ASCALE, 1e-12)
    }

    @Test
    fun gcsvFormatter_mapsDisplayRotationToGyroflowOrientation() {
        assertEquals("XYZ", com.example.cinema.GcsvFormatter.orientationForRotation(android.view.Surface.ROTATION_0))
        assertEquals("YxZ", com.example.cinema.GcsvFormatter.orientationForRotation(android.view.Surface.ROTATION_90))
        assertEquals("xyZ", com.example.cinema.GcsvFormatter.orientationForRotation(android.view.Surface.ROTATION_180))
        assertEquals("yXZ", com.example.cinema.GcsvFormatter.orientationForRotation(android.view.Surface.ROTATION_270))
    }

    @Test
    fun gcsvFormatter_formatsSampleRowsAndClampsNegativeTimestamp() {
        val row = com.example.cinema.GcsvFormatter.formatSampleRow(
            timestampMicros = 5000L,
            gx = 0.123456f,
            gy = -0.25f,
            gz = 0f,
            ax = 0.0f,
            ay = 9.8067f,
            az = -0.1f,
        )
        assertEquals("5000,0.123456,-0.250000,0.000000,0.0000,9.8067,-0.1000\n", row)

        val clamped = com.example.cinema.GcsvFormatter.formatSampleRow(
            timestampMicros = -42L,
            gx = 0f, gy = 0f, gz = 0f,
            ax = 0f, ay = 0f, az = 0f,
        )
        assertTrue(clamped.startsWith("0,"))
    }

    @Test
    fun aspectMatte_displayOrderContainsAllPresetsAndCyclesCleanly() {
        val all = com.example.cinema.AspectMatte.entries.toSet()
        val ordered = com.example.cinema.AspectMatte.displayOrder
        assertEquals(all.size, ordered.size)
        assertEquals(all, ordered.toSet())
        assertEquals(com.example.cinema.AspectMatte.NONE, ordered.first())
        assertEquals(com.example.cinema.AspectMatte.VERTICAL_916, ordered.last())
        assertEquals(com.example.cinema.AspectMatte.SCOPE_239, com.example.cinema.AspectMatte.NONE.next())
        assertEquals(com.example.cinema.AspectMatte.NONE, com.example.cinema.AspectMatte.VERTICAL_916.next())

        // Verify numeric order strictly decreases from widest scope to vertical portrait
        val numericRatios = ordered.mapNotNull { it.ratio }
        for (i in 0 until numericRatios.lastIndex) {
            assertTrue("Expected ${numericRatios[i]} > ${numericRatios[i + 1]}", numericRatios[i] > numericRatios[i + 1])
        }
    }

    @Test
    fun uiRecordMath_preservesOrientationAlignsTo16AndBoostsLowBitrate() {
        val (lw, lh) = com.example.cinema.UiRecordMath.computeScreenDimensions(2400, 1080)
        assertTrue(lw > lh)
        assertEquals(0, lw % 16)
        assertEquals(0, lh % 16)
        assertTrue(lw <= 1280)

        val (pw, ph) = com.example.cinema.UiRecordMath.computeScreenDimensions(1080, 2400)
        assertTrue(ph > pw)
        assertEquals(0, pw % 16)
        assertEquals(0, ph % 16)
        assertTrue(ph <= 1280)

        // Low proxy bitrate boosted to keep tiny UI text legible in tutorials
        assertEquals(3_000_000, com.example.cinema.UiRecordMath.computeTutorialBitrateBps(1))
        assertEquals(3_000_000, com.example.cinema.UiRecordMath.computeTutorialBitrateBps(2))
        assertEquals(4_000_000, com.example.cinema.UiRecordMath.computeTutorialBitrateBps(4))
        assertEquals(6_000_000, com.example.cinema.UiRecordMath.computeTutorialBitrateBps(10))
    }

    @Test
    fun horizonMath_computesRollPitchAcrossRotationsAndHysteresis() {
        val g = 9.81f
        // Upright portrait (ROTATION_0)
        val (r0, p0) = com.example.cinema.HorizonMath.computeRollPitch(0f, g, 0f, android.view.Surface.ROTATION_0)
        assertEquals(0f, r0, 0.05f)
        assertEquals(0f, p0, 0.05f)

        // Upright landscape left-up (ROTATION_90)
        val (r90, p90) = com.example.cinema.HorizonMath.computeRollPitch(g, 0f, 0f, android.view.Surface.ROTATION_90)
        assertEquals(0f, r90, 0.05f)
        assertEquals(0f, p90, 0.05f)

        // Upright reverse landscape (ROTATION_270)
        val (r270, _) = com.example.cinema.HorizonMath.computeRollPitch(-g, 0f, 0f, android.view.Surface.ROTATION_270)
        assertEquals(0f, r270, 0.05f)

        // Tilted 30 deg clockwise in portrait -> counter-rotates -30 deg
        val rad30 = Math.toRadians(30.0)
        val gx = (-g * kotlin.math.sin(rad30)).toFloat()
        val gy = (g * kotlin.math.cos(rad30)).toFloat()
        val (rTilt, _) = com.example.cinema.HorizonMath.computeRollPitch(gx, gy, 0f, android.view.Surface.ROTATION_0)
        assertEquals(-30f, rTilt, 0.1f)

        // Hysteresis prevents flickering around +/-1 degree
        assertTrue(com.example.cinema.HorizonMath.updateLevelHysteresis(0.8f, wasLevel = false))
        assertTrue(!com.example.cinema.HorizonMath.updateLevelHysteresis(1.2f, wasLevel = false))
        assertTrue(com.example.cinema.HorizonMath.updateLevelHysteresis(1.2f, wasLevel = true))
        assertTrue(!com.example.cinema.HorizonMath.updateLevelHysteresis(1.7f, wasLevel = true))
    }
}


