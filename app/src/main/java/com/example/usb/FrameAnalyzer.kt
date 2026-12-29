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

    fun decodeJpegScaled(bytes: ByteArray, maxLongEdge: Int = 1600): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val longEdge = maxOf(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (longEdge / (sampleSize * 2) >= maxLongEdge) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    } catch (_: Exception) {
        null
    }

    fun decodeUriScaled(context: Context, uriString: String, maxLongEdge: Int = 1920): Bitmap? = try {
        val uri = android.net.Uri.parse(uriString)
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val longEdge = maxOf(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (longEdge / (sampleSize * 2) >= maxLongEdge) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    } catch (_: Exception) {
        null
    }
}

/**
 * Zero-permission scoped MediaStore saver & reader for photos and proxy/SD clips
 * created by RP Tether in Pictures/RP Tether and Movies/RP Tether.
 */
object MediaStoreSaver {
    /**
     * Streams a JPEG, RAW (.CR3/.CR2), or MP4/MOV file directly into the appropriate scoped
     * MediaStore collection (Pictures / Download / Movies › RP Tether), deleting the pending
     * entry cleanly if the USB transfer fails or is aborted.
     */
    suspend fun saveStreamedMedia(
        context: Context,
        displayName: String,
        mediaKind: com.example.model.MediaKind,
        writer: suspend (java.io.OutputStream) -> Boolean,
    ): String? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val resolver = context.contentResolver
        val baseName = displayName.substringBeforeLast('.').ifBlank { "EOSRP_${System.currentTimeMillis()}" }
        val originalExt = displayName.substringAfterLast('.', "").lowercase()

        val (collection, safeName, mime, relPath) = when (mediaKind) {
            com.example.model.MediaKind.VIDEO -> {
                val ext = if (originalExt == "mov") "mov" else "mp4"
                val m = if (ext == "mov") "video/quicktime" else "video/mp4"
                MediaTarget(
                    android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    "$baseName.$ext",
                    m,
                    "Movies/RP Tether",
                )
            }
            com.example.model.MediaKind.RAW -> {
                val ext = if (originalExt == "cr2" || originalExt == "cr3") originalExt else "cr3"
                val uri = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI
                } else {
                    android.provider.MediaStore.Files.getContentUri("external")
                }
                MediaTarget(uri, "$baseName.$ext", "application/octet-stream", "Download/RP Tether")
            }
            com.example.model.MediaKind.JPEG -> MediaTarget(
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                "$baseName.jpg",
                "image/jpeg",
                "Pictures/RP Tether",
            )
        }

        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, safeName)
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val uri = try {
            resolver.insert(collection, values)
        } catch (_: Exception) {
            null
        } ?: return@withContext null

        val ok = try {
            val out = resolver.openOutputStream(uri) ?: return@withContext null.also {
                runCatching { resolver.delete(uri, null, null) }
            }
            out.use { stream -> writer(stream) }
        } catch (_: Exception) {
            false
        }

        if (!ok) {
            runCatching { resolver.delete(uri, null, null) }
            return@withContext null
        }

        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                values.clear()
                values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri.toString()
        } catch (_: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    private data class MediaTarget(
        val collection: android.net.Uri,
        val safeName: String,
        val mime: String,
        val relativePath: String,
    )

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
            val wrote = try {
                resolver.openOutputStream(uri)?.use { it.write(bytes); true } ?: false
            } catch (_: Exception) {
                false
            }
            if (!wrote) {
                runCatching { resolver.delete(uri, null, null) }
                return null
            }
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

    fun saveVideo(context: Context, bytes: ByteArray, displayName: String): String? {
        return try {
            val resolver = context.contentResolver
            val ext = if (displayName.endsWith(".mov", ignoreCase = true)) "mov" else "mp4"
            val mime = if (ext == "mov") "video/quicktime" else "video/mp4"
            val safeName = displayName.substringBeforeLast('.').ifBlank { "EOSRP_${System.currentTimeMillis()}" } + ".$ext"
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Video.Media.DISPLAY_NAME, safeName)
                put(android.provider.MediaStore.Video.Media.MIME_TYPE, mime)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    put(android.provider.MediaStore.Video.Media.RELATIVE_PATH, "Movies/RP Tether")
                    put(android.provider.MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return null
            val wrote = try {
                resolver.openOutputStream(uri)?.use { it.write(bytes); true } ?: false
            } catch (_: Exception) {
                false
            }
            if (!wrote) {
                runCatching { resolver.delete(uri, null, null) }
                return null
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                values.clear()
                values.put(android.provider.MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri.toString()
        } catch (_: Exception) {
            null
        }
    }

    suspend fun loadAppMedia(context: Context): List<com.example.model.LocalMediaItem> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val items = mutableListOf<com.example.model.LocalMediaItem>()

        // 1. Videos saved by RP Tether in Movies/RP Tether
        try {
            val videoProjection = arrayOf(
                android.provider.MediaStore.Video.Media._ID,
                android.provider.MediaStore.Video.Media.DISPLAY_NAME,
                android.provider.MediaStore.Video.Media.SIZE,
                android.provider.MediaStore.Video.Media.DATE_MODIFIED,
                android.provider.MediaStore.Video.Media.DURATION,
                android.provider.MediaStore.Video.Media.WIDTH,
                android.provider.MediaStore.Video.Media.HEIGHT,
            )
            val sel = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                "${android.provider.MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
            } else null
            val args = if (sel != null) arrayOf("%RP Tether%") else null
            resolver.query(
                android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                videoProjection,
                sel,
                args,
                "${android.provider.MediaStore.Video.Media.DATE_MODIFIED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media.DATE_MODIFIED)
                val durCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media.DURATION)
                val wCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media.HEIGHT)
                var count = 0
                while (cursor.moveToNext() && count < 40) {
                    val id = cursor.getLong(idCol)
                    val uri = android.content.ContentUris.withAppendedId(
                        android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id,
                    )
                    val size = cursor.getLong(sizeCol)
                    if (size <= 0L) continue
                    val thumb = loadVideoThumb(context, uri)
                    items.add(
                        com.example.model.LocalMediaItem(
                            uriString = uri.toString(),
                            filename = cursor.getString(nameCol) ?: "clip_$id.mp4",
                            isVideo = true,
                            sizeBytes = size,
                            dateModifiedSec = cursor.getLong(dateCol),
                            durationMs = cursor.getLong(durCol),
                            width = cursor.getInt(wCol),
                            height = cursor.getInt(hCol),
                            thumbnail = thumb,
                        ),
                    )
                    count++
                }
            }
        } catch (_: Exception) {
        }

        // 2. Photos saved by RP Tether in Pictures/RP Tether
        try {
            val imageProjection = arrayOf(
                android.provider.MediaStore.Images.Media._ID,
                android.provider.MediaStore.Images.Media.DISPLAY_NAME,
                android.provider.MediaStore.Images.Media.SIZE,
                android.provider.MediaStore.Images.Media.DATE_MODIFIED,
                android.provider.MediaStore.Images.Media.WIDTH,
                android.provider.MediaStore.Images.Media.HEIGHT,
            )
            val sel = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                "${android.provider.MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
            } else null
            val args = if (sel != null) arrayOf("%RP Tether%") else null
            resolver.query(
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                imageProjection,
                sel,
                args,
                "${android.provider.MediaStore.Images.Media.DATE_MODIFIED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media.DATE_MODIFIED)
                val wCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media.HEIGHT)
                var count = 0
                while (cursor.moveToNext() && count < 40) {
                    val id = cursor.getLong(idCol)
                    val uri = android.content.ContentUris.withAppendedId(
                        android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id,
                    )
                    val size = cursor.getLong(sizeCol)
                    if (size <= 0L) continue
                    val thumb = FrameAnalyzer.decodeUriScaled(context, uri.toString(), maxLongEdge = 320)
                    items.add(
                        com.example.model.LocalMediaItem(
                            uriString = uri.toString(),
                            filename = cursor.getString(nameCol) ?: "photo_$id.jpg",
                            isVideo = false,
                            sizeBytes = size,
                            dateModifiedSec = cursor.getLong(dateCol),
                            width = cursor.getInt(wCol),
                            height = cursor.getInt(hCol),
                            thumbnail = thumb,
                        ),
                    )
                    count++
                }
            }
        } catch (_: Exception) {
        }

        items.sortedByDescending { it.dateModifiedSec }
    }

    private fun loadVideoThumb(context: Context, uri: android.net.Uri): Bitmap? = try {
        val retriever = android.media.MediaMetadataRetriever()
        retriever.setDataSource(context, uri)
        val frame = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(0L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 320, 240)
        } else {
            retriever.frameAtTime
        }
        retriever.release()
        frame
    } catch (_: Exception) {
        null
    }
}

