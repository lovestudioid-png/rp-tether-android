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
}
