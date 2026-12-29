package com.example.cinema

import android.content.ContentValues
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import android.view.Display
import android.view.Surface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class GyroLogResult(
    val filename: String,
    val uriString: String,
    val sampleCount: Int,
    val avgHz: Float,
    val durationSec: Int,
    val sizeBytes: Long,
) {
    val sizeLabel: String
        get() = when {
            sizeBytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", sizeBytes / (1024f * 1024f))
            sizeBytes >= 1024 -> "${sizeBytes / 1024} KB"
            else -> "$sizeBytes B"
        }
}

/**
 * Pure formatting helpers for Gyroflow v1.3 `.gcsv` IMU logs.
 */
object GcsvFormatter {
    /** Microseconds -> seconds */
    const val TSCALE = 0.000001

    /** Android gyroscope already emits rad/s */
    const val GSCALE = 1.0

    /** Android accelerometer emits m/s^2; Gyroflow expects g-forces (1 / 9.80665) */
    const val ASCALE = 1.0 / 9.80665

    fun orientationForRotation(surfaceRotation: Int): String = when (surfaceRotation) {
        Surface.ROTATION_90 -> "YxZ"
        Surface.ROTATION_180 -> "xyZ"
        Surface.ROTATION_270 -> "yXZ"
        else -> "XYZ"
    }

    fun buildHeader(
        orientation: String,
        deviceModel: String = "Android",
        note: String = "Synced phone IMU for Canon EOS",
    ): String = buildString {
        append("GYROFLOW IMU LOG\n")
        append("version,1.3\n")
        append("id,RP_Tether_${deviceModel.replace(',', ' ').replace(' ', '_')}\n")
        append("orientation,$orientation\n")
        append("note,${note.replace(',', ' ')}\n")
        append("tscale,${String.format(Locale.US, "%.6f", TSCALE)}\n")
        append("gscale,${String.format(Locale.US, "%.1f", GSCALE)}\n")
        append("ascale,${String.format(Locale.US, "%.9f", ASCALE)}\n")
        append("t,gx,gy,gz,ax,ay,az\n")
    }

    fun formatSampleRow(
        timestampMicros: Long,
        gx: Float,
        gy: Float,
        gz: Float,
        ax: Float,
        ay: Float,
        az: Float,
    ): String = String.format(
        Locale.US,
        "%d,%.6f,%.6f,%.6f,%.4f,%.4f,%.4f\n",
        timestampMicros.coerceAtLeast(0L),
        gx, gy, gz,
        ax, ay, az,
    )
}

/**
 * High-rate phone gyroscope + accelerometer logger that runs on a dedicated HandlerThread
 * and streams Gyroflow-compatible `.gcsv` files directly into `Download/RP Tether`.
 */
class GyroflowLogger(
    private val context: Context,
    private val onLog: (String) -> Unit,
) : SensorEventListener {
    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val gyroSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE_UNCALIBRATED)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val accelSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    val hasGyroSensor: Boolean get() = gyroSensor != null
    val hasAccelSensor: Boolean get() = accelSensor != null

    private val active = AtomicBoolean(false)
    private val samplesWritten = AtomicInteger(0)

    @Volatile
    var currentHz: Float = 0f
        private set

    val isLogging: Boolean get() = active.get()
    val currentSampleCount: Int get() = samplesWritten.get()

    private var handlerThread: HandlerThread? = null
    private var sensorHandler: Handler? = null
    private var writer: BufferedWriter? = null
    private var outputUri: Uri? = null
    private var activeFilename: String = ""
    private var startTimestampNs: Long = -1L
    private var startWallMs: Long = 0L
    private var lastHzWindowMs: Long = 0L
    private var windowSamples: Int = 0
    private var bytesEstimate: Long = 0L

    private val lastAccel = FloatArray(3)
    private val fileDateFmt = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    fun start(clipTag: String? = null): Boolean {
        if (active.get()) return true
        val sm = sensorManager
        val gyro = gyroSensor
        if (sm == null || gyro == null) {
            onLog("Gyroflow logger skipped: no phone gyroscope sensor found")
            return false
        }

        val timestamp = fileDateFmt.format(Date())
        val safeTag = clipTag?.replace(Regex("[^A-Za-z0-9_-]"), "")?.take(16)
        val filename = if (!safeTag.isNullOrBlank()) {
            "RP_GYRO_${safeTag}_$timestamp.gcsv"
        } else {
            "RP_GYRO_$timestamp.gcsv"
        }

        val rotation = context.getSystemService(DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        val orientation = GcsvFormatter.orientationForRotation(rotation)

        return try {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/csv")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/RP Tether")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Downloads.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Files.getContentUri("external")
            }
            val uri = resolver.insert(collection, values) ?: return false
            val stream = resolver.openOutputStream(uri) ?: run {
                resolver.delete(uri, null, null)
                return false
            }

            val buffered = BufferedWriter(OutputStreamWriter(stream, Charsets.UTF_8), 16 * 1024)
            val header = GcsvFormatter.buildHeader(
                orientation = orientation,
                deviceModel = Build.MODEL ?: "Android",
            )
            buffered.write(header)

            val thread = HandlerThread("GyroflowImuThread").apply { start() }
            val handler = Handler(thread.looper)

            outputUri = uri
            writer = buffered
            activeFilename = filename
            handlerThread = thread
            sensorHandler = handler
            startTimestampNs = -1L
            startWallMs = System.currentTimeMillis()
            lastHzWindowMs = startWallMs
            windowSamples = 0
            bytesEstimate = header.length.toLong()
            samplesWritten.set(0)
            currentHz = 0f
            lastAccel[0] = 0f
            lastAccel[1] = 0f
            lastAccel[2] = 0f

            // 5000 us = 200Hz target sampling rate (ideal for Gyroflow rolling-shutter stabilization)
            val samplingUs = 5000
            accelSensor?.let { sm.registerListener(this, it, samplingUs, handler) }
            val ok = sm.registerListener(this, gyro, samplingUs, handler)
            if (!ok) {
                cleanupFailedStart()
                return false
            }
            active.set(true)
            val kind = if (gyro.type == Sensor.TYPE_GYROSCOPE_UNCALIBRATED) "uncalibrated" else "calibrated"
            onLog("Gyroflow IMU started ($kind gyro, orient=$orientation) -> $filename")
            true
        } catch (e: Exception) {
            onLog("Gyroflow logger start failed: ${e.message ?: "error"}")
            cleanupFailedStart()
            false
        }
    }

    suspend fun stop(): GyroLogResult? = withContext(Dispatchers.IO) {
        if (!active.compareAndSet(true, false)) return@withContext null
        try {
            sensorManager?.unregisterListener(this@GyroflowLogger)
        } catch (_: Exception) {
        }

        val uri = outputUri
        val filename = activeFilename
        val buffered = writer
        val thread = handlerThread
        writer = null
        outputUri = null
        handlerThread = null
        sensorHandler = null
        currentHz = 0f

        thread?.quitSafely()
        try {
            thread?.join(250L)
        } catch (_: InterruptedException) {
        }

        val totalSamples = samplesWritten.get()
        val elapsedMs = (System.currentTimeMillis() - startWallMs).coerceAtLeast(1L)
        val durationSec = (elapsedMs / 1000L).toInt()
        val avgHz = (totalSamples * 1000f) / elapsedMs
        val sizeBytes = bytesEstimate

        try {
            buffered?.flush()
            buffered?.close()
        } catch (_: Exception) {
        }

        if (uri == null || totalSamples == 0) {
            uri?.let {
                try {
                    context.contentResolver.delete(it, null, null)
                } catch (_: Exception) {
                }
            }
            return@withContext null
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                context.contentResolver.update(uri, values, null, null)
            }
            onLog("Gyroflow IMU saved: $filename ($totalSamples samples, ${String.format(Locale.US, "%.0f", avgHz)}Hz)")
            GyroLogResult(
                filename = filename,
                uriString = uri.toString(),
                sampleCount = totalSamples,
                avgHz = avgHz,
                durationSec = durationSec,
                sizeBytes = sizeBytes,
            )
        } catch (e: Exception) {
            onLog("Gyroflow finalize warning: ${e.message ?: "error"}")
            null
        }
    }

    private fun cleanupFailedStart() {
        active.set(false)
        try {
            sensorManager?.unregisterListener(this)
        } catch (_: Exception) {
        }
        try {
            writer?.close()
        } catch (_: Exception) {
        }
        outputUri?.let {
            try {
                context.contentResolver.delete(it, null, null)
            } catch (_: Exception) {
            }
        }
        handlerThread?.quitSafely()
        writer = null
        outputUri = null
        handlerThread = null
        sensorHandler = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!active.get()) return
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                lastAccel[0] = event.values[0]
                lastAccel[1] = event.values[1]
                lastAccel[2] = event.values[2]
            }
            Sensor.TYPE_GYROSCOPE, Sensor.TYPE_GYROSCOPE_UNCALIBRATED -> {
                val startNs = startTimestampNs.let { existing ->
                    if (existing < 0L) {
                        startTimestampNs = event.timestamp
                        event.timestamp
                    } else existing
                }
                val tMicros = (event.timestamp - startNs) / 1000L
                val row = GcsvFormatter.formatSampleRow(
                    timestampMicros = tMicros,
                    gx = event.values[0],
                    gy = event.values[1],
                    gz = event.values[2],
                    ax = lastAccel[0],
                    ay = lastAccel[1],
                    az = lastAccel[2],
                )
                try {
                    writer?.write(row)
                    bytesEstimate += row.length
                    samplesWritten.incrementAndGet()
                    windowSamples++
                    val now = System.currentTimeMillis()
                    val dt = now - lastHzWindowMs
                    if (dt >= 500L) {
                        currentHz = (windowSamples * 1000f) / dt
                        windowSamples = 0
                        lastHzWindowMs = now
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
