package com.example.cinema

import android.graphics.Bitmap
import android.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ScopeMode(val label: String) {
    NONE("Off"),
    HISTOGRAM("Hist"),
    WAVEFORM("Wave"),
    PARADE("Parade"),
    VECTORSCOPE("Vector"),
}

enum class ScopeSize(
    val shortLabel: String,
    val label: String,
    val waveWidthDp: Int,
    val waveHeightDp: Int,
    val vectorDp: Int,
    val histWidthDp: Int,
    val histHeightDp: Int,
) {
    SMALL("S", "Small", waveWidthDp = 160, waveHeightDp = 76, vectorDp = 112, histWidthDp = 134, histHeightDp = 48),
    MEDIUM("M", "Medium", waveWidthDp = 228, waveHeightDp = 112, vectorDp = 152, histWidthDp = 184, histHeightDp = 66),
    LARGE("L", "Large", waveWidthDp = 310, waveHeightDp = 154, vectorDp = 204, histWidthDp = 240, histHeightDp = 86),
    XL("XL", "XL", waveWidthDp = 400, waveHeightDp = 196, vectorDp = 248, histWidthDp = 300, histHeightDp = 108);

    fun next(): ScopeSize = entries[(ordinal + 1) % entries.size]
}

enum class AspectMatte(val label: String, val ratio: Float?) {
    NONE("Off", null),
    SCOPE_239("2.39:1", 2.39f),
    SCOPE_235("2.35:1", 2.35f),
    FLAT_185("1.85:1", 1.85f),
    HD_169("16:9", 16f / 9f),
    ACADEMY_43("4:3", 4f / 3f),
    SQUARE_11("1:1", 1f),
    VERTICAL_916("9:16", 9f / 16f),
    UNIVISIUM_200("2:1", 2.0f),
    FULL_FRAME_32("3:2", 3f / 2f),
    PORTRAIT_45("4:5", 4f / 5f),
    BROADCAST_149("14:9", 14f / 9f);

    fun next(): AspectMatte {
        val list = displayOrder
        val idx = list.indexOf(this)
        return if (idx < 0) NONE else list[(idx + 1) % list.size]
    }

    companion object {
        /** Ordered widest cinema scope to vertical social portrait for fast field cycling. */
        val displayOrder: List<AspectMatte> = listOf(
            NONE,
            SCOPE_239,
            SCOPE_235,
            UNIVISIUM_200,
            FLAT_185,
            HD_169,
            BROADCAST_149,
            FULL_FRAME_32,
            ACADEMY_43,
            SQUARE_11,
            PORTRAIT_45,
            VERTICAL_916,
        )
    }
}

enum class AnamorphicDesqueeze(val label: String, val factor: Float) {
    OFF("1.0x", 1.0f),
    X133("1.33x", 1.33f),
    X150("1.5x", 1.5f),
    X160("1.6x", 1.6f),
    X180("1.8x", 1.8f),
    X200("2.0x", 2.0f);

    fun outputAspect(baseAspect: Float = 1.5f): Float = (baseAspect * factor).coerceIn(1.0f, 3.8f)

    fun aspectLabel(baseAspect: Float = 1.5f): String {
        val ratio = outputAspect(baseAspect)
        return String.format("%.2f:1", ratio)
    }
}

enum class ImageFlipMode(val label: String, val scaleX: Float, val scaleY: Float) {
    NORMAL("Off", 1f, 1f),
    HORIZONTAL("H-Flip", -1f, 1f),
    VERTICAL("V-Flip", 1f, -1f),
    BOTH("180°", -1f, -1f),
}

/**
 * Cinema-standard exposure & color scope bitmap generators computed from
 * real live view frames: False Color IRE map, Luma Waveform, RGB Parade,
 * Vectorscope, and Blue-Only check.
 */
object CinemaScopes {

    /**
     * Generates a cinema False Color IRE exposure bitmap (SmallHD/ARRI inspired).
     */
    suspend fun renderFalseColor(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val w = 320
        val h = (source.height.toFloat() / source.width.coerceAtLeast(1) * w).toInt().coerceIn(90, 240)
        val scaled = Bitmap.createScaledBitmap(source, w, h, false)
        val px = IntArray(w * h)
        scaled.getPixels(px, 0, w, 0, 0, w, h)
        if (scaled !== source) scaled.recycle()

        for (i in px.indices) {
            val c = px[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val ire = (((r * 77 + g * 150 + b * 29) shr 8) * 100) / 255
            px[i] = ireToFalseColor(ire, (r * 77 + g * 150 + b * 29) shr 8)
        }
        Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun argbOpaque(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    fun ireToFalseColor(ire: Int, gray: Int): Int = when {
        ire <= 5 -> argbOpaque(120, 0, 190)       // Purple: crushed shadows
        ire <= 18 -> argbOpaque(30, 80, 220)      // Blue: deep shadow
        ire in 38..46 -> argbOpaque(34, 197, 94)  // Green: 18% middle gray anchor
        ire in 52..62 -> argbOpaque(244, 114, 182)// Pink: skin tone reference
        ire in 80..92 -> argbOpaque(245, 158, 11) // Yellow/Amber: bright highlight
        ire >= 93 -> argbOpaque(230, 57, 70)      // Red: clipped highlight
        else -> argbOpaque(gray, gray, gray)
    }

    /**
     * Generates a true monochrome blue-channel calibration view (for chroma noise / saturation checks).
     */
    suspend fun renderBlueOnly(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val w = 320
        val h = (source.height.toFloat() / source.width.coerceAtLeast(1) * w).toInt().coerceIn(90, 240)
        val scaled = Bitmap.createScaledBitmap(source, w, h, false)
        val px = IntArray(w * h)
        scaled.getPixels(px, 0, w, 0, 0, w, h)
        if (scaled !== source) scaled.recycle()

        for (i in px.indices) {
            val b = px[i] and 0xFF
            px[i] = Color.rgb(0, (b * 0.25f).toInt(), b)
        }
        Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Renders a real Luminance Waveform scope bitmap (horizontal position = image X, vertical = IRE 0..100%).
     */
    suspend fun renderWaveform(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val scopeW = 240
        val scopeH = 144
        val sampleH = 80
        val scaled = Bitmap.createScaledBitmap(source, scopeW, sampleH, false)
        val px = IntArray(scopeW * sampleH)
        scaled.getPixels(px, 0, scopeW, 0, 0, scopeW, sampleH)
        if (scaled !== source) scaled.recycle()

        val density = IntArray(scopeW * scopeH)
        for (y in 0 until sampleH) {
            val row = y * scopeW
            for (x in 0 until scopeW) {
                val c = px[row + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val luma = ((r * 77 + g * 150 + b * 29) shr 8).coerceIn(0, 255)
                val sy = (scopeH - 1) - (luma * (scopeH - 1) / 255)
                val idx = sy * scopeW + x
                density[idx] = (density[idx] + 42).coerceAtMost(255)
            }
        }

        val out = IntArray(scopeW * scopeH)
        for (i in out.indices) {
            val d = density[i]
            if (d > 0) {
                val g = (110 + (d * 145) / 255).coerceAtMost(255)
                val rb = (d * 210) / 255
                out[i] = Color.argb(235, rb, g, rb)
            }
        }
        drawScopeGraticule(out, scopeW, scopeH)
        Bitmap.createBitmap(out, scopeW, scopeH, Bitmap.Config.ARGB_8888)
    }

    /**
     * Renders a real RGB Parade scope bitmap with R, G, and B vertical traces side-by-side.
     */
    suspend fun renderParade(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val segW = 80
        val scopeW = segW * 3
        val scopeH = 144
        val sampleH = 72
        val scaled = Bitmap.createScaledBitmap(source, segW, sampleH, false)
        val px = IntArray(segW * sampleH)
        scaled.getPixels(px, 0, segW, 0, 0, segW, sampleH)
        if (scaled !== source) scaled.recycle()

        val rDens = IntArray(segW * scopeH)
        val gDens = IntArray(segW * scopeH)
        val bDens = IntArray(segW * scopeH)

        for (y in 0 until sampleH) {
            val row = y * segW
            for (x in 0 until segW) {
                val c = px[row + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val ry = (scopeH - 1) - (r * (scopeH - 1) / 255)
                val gy = (scopeH - 1) - (g * (scopeH - 1) / 255)
                val by = (scopeH - 1) - (b * (scopeH - 1) / 255)
                rDens[ry * segW + x] = (rDens[ry * segW + x] + 48).coerceAtMost(255)
                gDens[gy * segW + x] = (gDens[gy * segW + x] + 48).coerceAtMost(255)
                bDens[by * segW + x] = (bDens[by * segW + x] + 48).coerceAtMost(255)
            }
        }

        val out = IntArray(scopeW * scopeH)
        for (y in 0 until scopeH) {
            val rowOut = y * scopeW
            val rowIn = y * segW
            for (x in 0 until segW) {
                val rv = rDens[rowIn + x]
                val gv = gDens[rowIn + x]
                val bv = bDens[rowIn + x]
                if (rv > 0) out[rowOut + x] = Color.argb(235, 255, (rv * 0.35f).toInt(), (rv * 0.35f).toInt())
                if (gv > 0) out[rowOut + segW + x] = Color.argb(235, (gv * 0.3f).toInt(), 255, (gv * 0.45f).toInt())
                if (bv > 0) out[rowOut + segW * 2 + x] = Color.argb(235, (bv * 0.35f).toInt(), (bv * 0.65f).toInt(), 255)
            }
        }
        drawScopeGraticule(out, scopeW, scopeH)
        Bitmap.createBitmap(out, scopeW, scopeH, Bitmap.Config.ARGB_8888)
    }

    /**
     * Renders a real Vectorscope (Cb/Cr polar chrominance plot).
     */
    suspend fun renderVectorscope(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val size = 156
        val half = size / 2f
        val scaled = Bitmap.createScaledBitmap(source, 112, 74, false)
        val px = IntArray(112 * 74)
        scaled.getPixels(px, 0, 112, 0, 0, 112, 74)
        if (scaled !== source) scaled.recycle()

        val density = IntArray(size * size)
        for (c in px) {
            val r = ((c shr 16) and 0xFF) / 255f
            val g = ((c shr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            val cb = -0.168736f * r - 0.331264f * g + 0.5f * b
            val cr = 0.5f * r - 0.418688f * g - 0.081312f * b
            val sx = (half + cb * size * 0.92f).toInt().coerceIn(0, size - 1)
            val sy = (half - cr * size * 0.92f).toInt().coerceIn(0, size - 1)
            val idx = sy * size + sx
            density[idx] = (density[idx] + 55).coerceAtMost(255)
        }

        val out = IntArray(size * size)
        for (i in out.indices) {
            val d = density[i]
            if (d > 0) {
                out[i] = Color.argb(235, (d * 0.6f).toInt().coerceAtLeast(40), 235, (d * 0.9f).toInt().coerceAtLeast(110))
            }
        }
        Bitmap.createBitmap(out, size, size, Bitmap.Config.ARGB_8888)
    }

    private fun drawScopeGraticule(out: IntArray, w: Int, h: Int) {
        val lineColor = Color.argb(75, 160, 170, 185)
        val ireLevels = intArrayOf(0, 25, 50, 75, 100)
        for (ire in ireLevels) {
            val y = ((h - 1) - (ire * (h - 1) / 100)).coerceIn(0, h - 1)
            val row = y * w
            for (x in 0 until w step 2) {
                if (out[row + x] == 0) out[row + x] = lineColor
            }
        }
    }

    fun formatTimecode(elapsedSeconds: Int, fps: Int = 24): String {
        val h = elapsedSeconds / 3600
        val m = (elapsedSeconds % 3600) / 60
        val s = elapsedSeconds % 60
        val f = (elapsedSeconds * fps) % fps
        return String.format("%02d:%02d:%02d:%02d", h, m, s, f)
    }
}
