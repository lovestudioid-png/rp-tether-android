package com.example.cinema

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.floor
import kotlin.math.pow

/**
 * Represents a cinema 3D Look-Up Table (LUT), either built-in or imported
 * from a standard Adobe/DaVinci Resolve .cube file.
 */
data class CinemaLut(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val isCustom: Boolean = false,
    val filePath: String? = null,
)

/**
 * Parsed 3D RGB LUT cube storing flattened [r, g, b] floats in 0f..1f range.
 * Layout follows .cube spec: R varies fastest, then G, then B.
 */
class Lut3D(
    val name: String,
    val size: Int,
    val table: FloatArray,
) {
    /**
     * Trilinear interpolation of an input RGB pixel in [0f, 1f].
     */
    fun sample(rIn: Float, gIn: Float, bIn: Float): FloatArray {
        val maxIdx = (size - 1).toFloat()
        val r = rIn.coerceIn(0f, 1f) * maxIdx
        val g = gIn.coerceIn(0f, 1f) * maxIdx
        val b = bIn.coerceIn(0f, 1f) * maxIdx

        val r0 = floor(r).toInt().coerceIn(0, size - 1)
        val g0 = floor(g).toInt().coerceIn(0, size - 1)
        val b0 = floor(b).toInt().coerceIn(0, size - 1)
        val r1 = (r0 + 1).coerceAtMost(size - 1)
        val g1 = (g0 + 1).coerceAtMost(size - 1)
        val b1 = (b0 + 1).coerceAtMost(size - 1)

        val fr = r - r0
        val fg = g - g0
        val fb = b - b0

        val strideG = size
        val strideB = size * size

        fun idx(ri: Int, gi: Int, bi: Int) = (bi * strideB + gi * strideG + ri) * 3

        val i000 = idx(r0, g0, b0)
        val i100 = idx(r1, g0, b0)
        val i010 = idx(r0, g1, b0)
        val i110 = idx(r1, g1, b0)
        val i001 = idx(r0, g0, b1)
        val i101 = idx(r1, g0, b1)
        val i011 = idx(r0, g1, b1)
        val i111 = idx(r1, g1, b1)

        val out = FloatArray(3)
        for (c in 0..2) {
            val c00 = table[i000 + c] + (table[i100 + c] - table[i000 + c]) * fr
            val c10 = table[i010 + c] + (table[i110 + c] - table[i010 + c]) * fr
            val c01 = table[i001 + c] + (table[i101 + c] - table[i001 + c]) * fr
            val c11 = table[i011 + c] + (table[i111 + c] - table[i011 + c]) * fr
            val c0 = c00 + (c10 - c00) * fg
            val c1 = c01 + (c11 - c01) * fg
            out[c] = (c0 + (c1 - c0) * fb).coerceIn(0f, 1f)
        }
        return out
    }
}

object LutEngine {
    const val LUT_NONE_ID = "none"
    const val LUT_REC709_ID = "rec709"
    const val LUT_CLOG_709_ID = "clog_709"
    const val LUT_TEAL_ORANGE_ID = "teal_orange"
    const val LUT_FILM_2383_ID = "film_2383"
    const val LUT_BLEACH_BYPASS_ID = "bleach_bypass"
    const val LUT_MONO_ID = "cinema_mono"
    const val LUT_GOLDEN_ID = "golden_hour"

    val BUILT_IN_LUTS: List<CinemaLut> = listOf(
        CinemaLut(LUT_NONE_ID, "Bypass", "Raw", "Unmodified camera live feed"),
        CinemaLut(LUT_REC709_ID, "Rec.709", "Technical", "Standard broadcast contrast & neutral color"),
        CinemaLut(LUT_CLOG_709_ID, "C-Log→709", "Technical", "Lifts flat log gamma into viewing contrast"),
        CinemaLut(LUT_FILM_2383_ID, "Film 2383", "Cinema", "Classic print curve with warm highlights"),
        CinemaLut(LUT_TEAL_ORANGE_ID, "Teal/Org", "Cinema", "Complementary cyan shadows & warm skin tones"),
        CinemaLut(LUT_BLEACH_BYPASS_ID, "Bleach", "Cinema", "High-contrast desaturated silver retention"),
        CinemaLut(LUT_GOLDEN_ID, "Golden", "Creative", "Warm sunset highlight push with soft contrast"),
        CinemaLut(LUT_MONO_ID, "Mono Hi-C", "Cinema", "Panchromatic high-contrast cinema black & white"),
    )

    private val cachedCubes = ConcurrentHashMap<String, Lut3D>()

    /**
     * Parses a standard .cube 3D LUT file safely with strict size limits (up to 65^3).
     */
    fun parseCube(input: InputStream, fallbackName: String): Result<Lut3D> = runCatching {
        var title = fallbackName
        var size = 0
        val values = ArrayList<Float>(17 * 17 * 17 * 3)
        var minR = 0f
        var minG = 0f
        var minB = 0f
        var maxR = 1f
        var maxG = 1f
        var maxB = 1f

        input.bufferedReader().useLines { lines ->
            for (raw in lines) {
                val line = raw.removePrefix("\uFEFF").trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                when {
                    line.startsWith("TITLE", ignoreCase = true) -> {
                        title = line.substringAfter(' ').trim().trim('"').ifBlank { fallbackName }
                    }
                    line.startsWith("LUT_3D_SIZE", ignoreCase = true) -> {
                        size = line.substringAfterLast(' ').toIntOrNull()
                            ?: error("Invalid LUT_3D_SIZE")
                        require(size in 2..65) { "Unsupported LUT cube size: $size" }
                    }
                    line.startsWith("DOMAIN_MIN", ignoreCase = true) -> {
                        val parts = line.split(Regex("\\s+"))
                        if (parts.size >= 4) {
                            minR = parts[1].toFloatOrNull() ?: 0f
                            minG = parts[2].toFloatOrNull() ?: 0f
                            minB = parts[3].toFloatOrNull() ?: 0f
                        }
                    }
                    line.startsWith("DOMAIN_MAX", ignoreCase = true) -> {
                        val parts = line.split(Regex("\\s+"))
                        if (parts.size >= 4) {
                            maxR = parts[1].toFloatOrNull() ?: 1f
                            maxG = parts[2].toFloatOrNull() ?: 1f
                            maxB = parts[3].toFloatOrNull() ?: 1f
                        }
                    }
                    line[0].isDigit() || line[0] == '-' || line[0] == '.' -> {
                        val parts = line.split(Regex("\\s+"))
                        if (parts.size >= 3) {
                            val rv = parts[0].toFloatOrNull()
                            val gv = parts[1].toFloatOrNull()
                            val bv = parts[2].toFloatOrNull()
                            if (rv != null && gv != null && bv != null) {
                                val nr = if (maxR > minR) (rv - minR) / (maxR - minR) else rv
                                val ng = if (maxG > minG) (gv - minG) / (maxG - minG) else gv
                                val nb = if (maxB > minB) (bv - minB) / (maxB - minB) else bv
                                values.add(nr.coerceIn(0f, 1f))
                                values.add(ng.coerceIn(0f, 1f))
                                values.add(nb.coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }
        }

        require(size in 2..65) { "Missing LUT_3D_SIZE in .cube file" }
        val expected = size * size * size * 3
        require(values.size >= expected) { "Incomplete LUT data (${values.size / 3} vs ${size * size * size} entries)" }
        val arr = FloatArray(expected) { values[it] }
        Lut3D(title, size, arr)
    }

    fun getBuiltInLut(id: String): Lut3D? {
        if (id == LUT_NONE_ID) return null
        cachedCubes[id]?.let { return it }
        val cube = when (id) {
            LUT_REC709_ID -> buildProceduralCube("Rec.709", 17) { r, g, b ->
                val cr = sCurve(r, 0.28f)
                val cg = sCurve(g, 0.28f)
                val cb = sCurve(b, 0.28f)
                floatArrayOf(cr, cg, cb)
            }
            LUT_CLOG_709_ID -> buildProceduralCube("C-Log→709", 17) { r, g, b ->
                fun liftLog(v: Float): Float {
                    val lifted = ((v - 0.11f) / 0.80f).coerceIn(0f, 1f)
                    return sCurve(lifted.pow(1.22f), 0.52f)
                }
                val lr = liftLog(r)
                val lg = liftLog(g)
                val lb = liftLog(b)
                val luma = 0.2126f * lr + 0.7152f * lg + 0.0722f * lb
                val sat = 1.28f
                floatArrayOf(
                    (luma + (lr - luma) * sat).coerceIn(0f, 1f),
                    (luma + (lg - luma) * sat).coerceIn(0f, 1f),
                    (luma + (lb - luma) * sat).coerceIn(0f, 1f),
                )
            }
            LUT_FILM_2383_ID -> buildProceduralCube("Film 2383", 17) { r, g, b ->
                val cr = 0.03f + sCurve(r, 0.45f) * 0.94f
                val cg = 0.03f + sCurve(g, 0.42f) * 0.93f
                val cb = 0.05f + sCurve(b, 0.36f) * 0.88f
                val luma = 0.299f * cr + 0.587f * cg + 0.114f * cb
                val warm = luma * 0.05f
                val cool = (1f - luma) * 0.045f
                floatArrayOf(
                    (cr + warm - cool * 0.4f).coerceIn(0f, 1f),
                    (cg + warm * 0.25f).coerceIn(0f, 1f),
                    (cb - warm * 0.5f + cool).coerceIn(0f, 1f),
                )
            }
            LUT_TEAL_ORANGE_ID -> buildProceduralCube("Teal/Org", 17) { r, g, b ->
                val sr = sCurve(r, 0.40f)
                val sg = sCurve(g, 0.38f)
                val sb = sCurve(b, 0.38f)
                val luma = 0.299f * sr + 0.587f * sg + 0.114f * sb
                val shadowW = (1f - luma).pow(1.4f)
                val highW = luma.pow(1.1f)
                floatArrayOf(
                    (sr + 0.10f * highW - 0.09f * shadowW).coerceIn(0f, 1f),
                    (sg + 0.02f * highW + 0.03f * shadowW).coerceIn(0f, 1f),
                    (sb - 0.08f * highW + 0.11f * shadowW).coerceIn(0f, 1f),
                )
            }
            LUT_BLEACH_BYPASS_ID -> buildProceduralCube("Bleach", 17) { r, g, b ->
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                val sat = 0.36f
                val dr = luma + (r - luma) * sat
                val dg = luma + (g - luma) * sat
                val db = luma + (b - luma) * sat
                floatArrayOf(
                    sCurve(dr, 0.72f),
                    sCurve(dg, 0.72f),
                    sCurve(db, 0.72f),
                )
            }
            LUT_GOLDEN_ID -> buildProceduralCube("Golden", 17) { r, g, b ->
                val cr = sCurve(r, 0.25f) * 1.07f + 0.03f
                val cg = sCurve(g, 0.25f) * 1.01f + 0.01f
                val cb = sCurve(b, 0.25f) * 0.87f
                floatArrayOf(cr.coerceIn(0f, 1f), cg.coerceIn(0f, 1f), cb.coerceIn(0f, 1f))
            }
            LUT_MONO_ID -> buildProceduralCube("Mono Hi-C", 17) { r, g, b ->
                // Red-filter cinema B&W weighting
                val y = sCurve((0.36f * r + 0.52f * g + 0.12f * b).coerceIn(0f, 1f), 0.62f)
                floatArrayOf(y, y, y)
            }
            else -> return null
        }
        cachedCubes[id] = cube
        return cube
    }

    fun loadCustomLuts(context: Context): List<CinemaLut> {
        val dir = File(context.filesDir, "luts")
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f -> f.isFile && f.extension.equals("cube", true) }
            ?.sortedBy { it.name.lowercase() }
            ?.map { file ->
                CinemaLut(
                    id = "custom:${file.name}",
                    name = file.nameWithoutExtension.take(16),
                    category = "Imported",
                    description = ".cube 3D LUT",
                    isCustom = true,
                    filePath = file.absolutePath,
                )
            } ?: emptyList()
    }

    fun resolveLut(context: Context, id: String): Lut3D? {
        if (id == LUT_NONE_ID) return null
        if (!id.startsWith("custom:")) return getBuiltInLut(id)
        cachedCubes[id]?.let { return it }
        val fileName = id.removePrefix("custom:")
        val file = File(File(context.filesDir, "luts"), fileName)
        if (!file.exists()) return null
        return file.inputStream().use { stream ->
            parseCube(stream, file.nameWithoutExtension).getOrNull()?.also {
                cachedCubes[id] = it
            }
        }
    }

    fun importCubeFile(context: Context, displayName: String, input: InputStream): Result<CinemaLut> {
        val parsed = parseCube(input, displayName.substringBeforeLast('.'))
        return parsed.map { cube ->
            val dir = File(context.filesDir, "luts").apply { mkdirs() }
            val safeBase = displayName.substringBeforeLast('.')
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "custom_lut" }
            val target = File(dir, "$safeBase.cube")
            // Re-serialize cleanly so corrupted extras never linger
            target.bufferedWriter().use { writer ->
                writer.write("TITLE \"${cube.name}\"\n")
                writer.write("LUT_3D_SIZE ${cube.size}\n")
                val entries = cube.size * cube.size * cube.size
                for (i in 0 until entries) {
                    val o = i * 3
                    writer.write("${cube.table[o]} ${cube.table[o + 1]} ${cube.table[o + 2]}\n")
                }
            }
            val id = "custom:${target.name}"
            cachedCubes[id] = cube
            CinemaLut(
                id = id,
                name = cube.name.take(16),
                category = "Imported",
                description = ".cube ${cube.size}³ 3D LUT",
                isCustom = true,
                filePath = target.absolutePath,
            )
        }
    }

    fun deleteCustomLut(context: Context, id: String): Boolean {
        if (!id.startsWith("custom:")) return false
        cachedCubes.remove(id)
        val file = File(File(context.filesDir, "luts"), id.removePrefix("custom:"))
        return file.delete()
    }

    /**
     * Applies a 3D LUT to a bitmap with optional intensity blend and vertical split compare.
     */
    suspend fun applyLut(
        source: Bitmap,
        lut: Lut3D,
        intensity: Float,
        splitCompare: Boolean,
        splitPosition: Float = 0.5f,
        maxSide: Int = 512,
    ): Bitmap = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height
        val mix = intensity.coerceIn(0f, 1f)
        if (mix <= 0.01f) return@withContext source

        // Crisp monitor-resolution buffer for smooth real-time LUT preview on mobile CPUs
        val scale = if (w > maxSide) maxSide.toFloat() / w else 1f
        val tw = (w * scale).toInt().coerceAtLeast(1)
        val th = (h * scale).toInt().coerceAtLeast(1)
        val working = if (scale < 1f) Bitmap.createScaledBitmap(source, tw, th, true) else source

        val pixels = IntArray(tw * th)
        working.getPixels(pixels, 0, tw, 0, 0, tw, th)
        if (working !== source) working.recycle()

        val splitX = if (splitCompare) (tw * splitPosition.coerceIn(0.05f, 0.95f)).toInt() else -1

        val size = lut.size
        val sizeM1 = size - 1
        val scaleIdx = sizeM1 / 255f
        val tbl = lut.table
        val strideG = size * 3
        val strideB = size * size * 3

        for (y in 0 until th) {
            val row = y * tw
            val startX = if (splitCompare) splitX.coerceIn(0, tw) else 0
            for (x in startX until tw) {
                val idx = row + x
                val px = pixels[idx]
                val ri = (px shr 16) and 0xFF
                val gi = (px shr 8) and 0xFF
                val bi = px and 0xFF

                val rf = ri * scaleIdx
                val gf = gi * scaleIdx
                val bf = bi * scaleIdx
                val r0 = rf.toInt().coerceIn(0, sizeM1)
                val g0 = gf.toInt().coerceIn(0, sizeM1)
                val b0 = bf.toInt().coerceIn(0, sizeM1)
                val r1 = if (r0 < sizeM1) r0 + 1 else r0
                val g1 = if (g0 < sizeM1) g0 + 1 else g0
                val b1 = if (b0 < sizeM1) b0 + 1 else b0
                val fr = rf - r0
                val fg = gf - g0
                val fb = bf - b0

                val oR0 = r0 * 3
                val oR1 = r1 * 3
                val oG0 = g0 * strideG
                val oG1 = g1 * strideG
                val oB0 = b0 * strideB
                val oB1 = b1 * strideB

                val i000 = oB0 + oG0 + oR0
                val i100 = oB0 + oG0 + oR1
                val i010 = oB0 + oG1 + oR0
                val i110 = oB0 + oG1 + oR1
                val i001 = oB1 + oG0 + oR0
                val i101 = oB1 + oG0 + oR1
                val i011 = oB1 + oG1 + oR0
                val i111 = oB1 + oG1 + oR1

                // Red
                val r00 = tbl[i000] + (tbl[i100] - tbl[i000]) * fr
                val r10 = tbl[i010] + (tbl[i110] - tbl[i010]) * fr
                val r01 = tbl[i001] + (tbl[i101] - tbl[i001]) * fr
                val r11 = tbl[i011] + (tbl[i111] - tbl[i011]) * fr
                val outR = (r00 + (r10 - r00) * fg) + ((r01 + (r11 - r01) * fg) - (r00 + (r10 - r00) * fg)) * fb

                // Green
                val g00 = tbl[i000 + 1] + (tbl[i100 + 1] - tbl[i000 + 1]) * fr
                val g10 = tbl[i010 + 1] + (tbl[i110 + 1] - tbl[i010 + 1]) * fr
                val g01 = tbl[i001 + 1] + (tbl[i101 + 1] - tbl[i001 + 1]) * fr
                val g11 = tbl[i011 + 1] + (tbl[i111 + 1] - tbl[i011 + 1]) * fr
                val outG = (g00 + (g10 - g00) * fg) + ((g01 + (g11 - g01) * fg) - (g00 + (g10 - g00) * fg)) * fb

                // Blue
                val b00 = tbl[i000 + 2] + (tbl[i100 + 2] - tbl[i000 + 2]) * fr
                val b10 = tbl[i010 + 2] + (tbl[i110 + 2] - tbl[i010 + 2]) * fr
                val b01 = tbl[i001 + 2] + (tbl[i101 + 2] - tbl[i001 + 2]) * fr
                val b11 = tbl[i011 + 2] + (tbl[i111 + 2] - tbl[i011 + 2]) * fr
                val outB = (b00 + (b10 - b00) * fg) + ((b01 + (b11 - b01) * fg) - (b00 + (b10 - b00) * fg)) * fb

                val mr = (ri + (outR * 255f - ri) * mix).toInt().coerceIn(0, 255)
                val mg = (gi + (outG * 255f - gi) * mix).toInt().coerceIn(0, 255)
                val mb = (bi + (outB * 255f - bi) * mix).toInt().coerceIn(0, 255)
                pixels[idx] = (0xFF shl 24) or (mr shl 16) or (mg shl 8) or mb
            }
        }
        Bitmap.createBitmap(pixels, tw, th, Bitmap.Config.ARGB_8888)
    }

    private fun buildProceduralCube(
        name: String,
        size: Int,
        transform: (Float, Float, Float) -> FloatArray,
    ): Lut3D {
        val table = FloatArray(size * size * size * 3)
        val denom = (size - 1).toFloat()
        var ptr = 0
        for (b in 0 until size) {
            val bf = b / denom
            for (g in 0 until size) {
                val gf = g / denom
                for (r in 0 until size) {
                    val rf = r / denom
                    val res = transform(rf, gf, bf)
                    table[ptr++] = res[0].coerceIn(0f, 1f)
                    table[ptr++] = res[1].coerceIn(0f, 1f)
                    table[ptr++] = res[2].coerceIn(0f, 1f)
                }
            }
        }
        return Lut3D(name, size, table)
    }

    private fun sCurve(x: Float, strength: Float): Float {
        val clamped = x.coerceIn(0f, 1f)
        val smooth = clamped * clamped * (3f - 2f * clamped)
        return clamped + (smooth - clamped) * strength
    }
}
