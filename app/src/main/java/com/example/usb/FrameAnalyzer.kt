package com.example.usb

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Computes real-time luminance/RGB histograms, focus peaking edge maps,
 * and zebra highlight clipping masks from actual decoded live view JPEG frames.
 */
data class HistogramData(
    val luminance: FloatArray = FloatArray(48),
    val red: FloatArray = FloatArray(48),
    val green: FloatArray = FloatArray(48),
    val blue: FloatArray = FloatArray(48),
    val highlightClipPercent: Float = 0f,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HistogramData) return false
        return luminance.contentEquals(other.luminance) &&
            highlightClipPercent == other.highlightClipPercent
    }

    override fun hashCode(): Int = luminance.contentHashCode()
}

object FrameAnalyzer {
    private const val BINS = 48

    suspend fun analyze(bitmap: Bitmap): HistogramData = withContext(Dispatchers.Default) {
        val sampleW = 96
        val sampleH = 64
        val scaled = Bitmap.createScaledBitmap(bitmap, sampleW, sampleH, false)
        val pixels = IntArray(sampleW * sampleH)
        scaled.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)
        if (scaled !== bitmap) scaled.recycle()

        val lumaCounts = IntArray(BINS)
        val rCounts = IntArray(BINS)
        val gCounts = IntArray(BINS)
        val bCounts = IntArray(BINS)
        var clipped = 0

        for (px in pixels) {
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            val luma = (0.299f * r + 0.587f * g + 0.114f * b).toInt().coerceIn(0, 255)
            if (luma >= 242) clipped++
            lumaCounts[(luma * (BINS - 1)) / 255]++
            rCounts[(r * (BINS - 1)) / 255]++
            gCounts[(g * (BINS - 1)) / 255]++
            bCounts[(b * (BINS - 1)) / 255]++
        }

        val maxVal = maxOf(
            lumaCounts.maxOrNull() ?: 1,
            rCounts.maxOrNull() ?: 1,
            gCounts.maxOrNull() ?: 1,
            bCounts.maxOrNull() ?: 1,
            1,
        ).toFloat()

        HistogramData(
            luminance = FloatArray(BINS) { (lumaCounts[it] / maxVal).coerceIn(0f, 1f) },
            red = FloatArray(BINS) { (rCounts[it] / maxVal).coerceIn(0f, 1f) },
            green = FloatArray(BINS) { (gCounts[it] / maxVal).coerceIn(0f, 1f) },
            blue = FloatArray(BINS) { (bCounts[it] / maxVal).coerceIn(0f, 1f) },
            highlightClipPercent = (clipped.toFloat() / pixels.size) * 100f,
        )
    }

    /**
     * Generates a lightweight ARGB overlay bitmap highlighting high-contrast focus edges
     * (crimson peaking) and/or overexposed highlights (amber zebra stripes).
     */
    suspend fun buildOverlayMask(
        source: Bitmap,
        focusPeaking: Boolean,
        zebra: Boolean,
        zebraIreThreshold: Int = 95,
    ): Bitmap? = withContext(Dispatchers.Default) {
        if (!focusPeaking && !zebra) return@withContext null
        val w = 240
        val h = (source.height.toFloat() / source.width.coerceAtLeast(1) * w).toInt().coerceIn(60, 240)
        val scaled = Bitmap.createScaledBitmap(source, w, h, false)
        val src = IntArray(w * h)
        scaled.getPixels(src, 0, w, 0, 0, w, h)
        if (scaled !== source) scaled.recycle()

        val luma = IntArray(w * h)
        for (i in src.indices) {
            val px = src[i]
            luma[i] = (((px shr 16) and 0xFF) * 77 + ((px shr 8) and 0xFF) * 150 + (px and 0xFF) * 29) shr 8
        }

        val out = IntArray(w * h)
        val peakingColor = Color.argb(215, 230, 57, 70) // tally crimson edge highlight
        val zebraColor = Color.argb(150, 245, 158, 11) // amber stripe
        val zebraLuma = ((zebraIreThreshold.coerceIn(50, 100) * 255) / 100)

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                if (zebra && luma[idx] >= zebraLuma && ((x + y) % 6 < 2)) {
                    out[idx] = zebraColor
                }
                if (focusPeaking) {
                    val gx = abs(luma[idx + 1] - luma[idx - 1])
                    val gy = abs(luma[idx + w] - luma[idx - w])
                    if (gx + gy > 46) {
                        out[idx] = peakingColor
                    }
                }
            }
        }
        Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    fun decodeJpeg(bytes: ByteArray): Bitmap? = try {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (_: Exception) {
        null
    }
}

/**
 * Zero-permission scoped MediaStore saver for captured photos downloaded over USB-C.
 */
object MediaStoreSaver {
    fun saveJpeg(context: Context, bytes: ByteArray, displayName: String): String? {
        return try {
            val resolver = context.contentResolver
            val safeName = displayName.substringBeforeLast('.').ifBlank { "EOSRP_${System.currentTimeMillis()}" } + ".jpg"
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, safeName)
                put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/RP Tether")
                    put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return null
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return null
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                values.clear()
                values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri.toString()
        } catch (_: Exception) {
            null
        }
    }
}
