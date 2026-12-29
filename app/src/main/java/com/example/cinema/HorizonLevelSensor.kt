package com.example.cinema

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

@Immutable
data class HorizonLevelState(
    val rollDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val isLevel: Boolean = false,
    val hasSensor: Boolean = false,
)

/**
 * Pure tilt math decoupled from Android SensorManager for reliable JVM unit testing.
 * Returns (rollDeg, pitchDeg) relative to the current screen orientation.
 */
object HorizonMath {
    const val LEVEL_ENTER_DEG = 1.0f
    const val LEVEL_EXIT_DEG = 1.5f

    /**
     * Remaps a raw gravity vector (m/s^2 in natural device axes) into display coordinates
     * and computes horizon roll angle (degrees, clamped to -90..90) and forward/back pitch.
     */
    fun computeRollPitch(
        gx: Float,
        gy: Float,
        gz: Float,
        displayRotation: Int,
    ): Pair<Float, Float> {
        // Screen-aligned right (+rx) and up (+ry) gravity components
        val rx: Float
        val ry: Float
        when (displayRotation) {
            Surface.ROTATION_90 -> {
                rx = -gy
                ry = gx
            }
            Surface.ROTATION_180 -> {
                rx = -gx
                ry = -gy
            }
            Surface.ROTATION_270 -> {
                rx = gy
                ry = -gx
            }
            else -> {
                rx = gx
                ry = gy
            }
        }

        // Android TYPE_GRAVITY / TYPE_ACCELEROMETER reports upward reaction force (+ry when upright).
        // Upright level: ry > 0, rx == 0 -> roll == 0 deg.
        // Tilting clockwise by +theta produces rx < 0 -> atan2(rx, ry) == -theta, matching Compose rotationZ.
        val rawRollRad = atan2(rx.toDouble(), ry.toDouble())
        val rollDeg = Math.toDegrees(rawRollRad).toFloat().coerceIn(-90f, 90f)

        // Pitch: tilt forward/backward out of the vertical plane
        val horizMag = sqrt((rx * rx + ry * ry).toDouble()).toFloat().coerceAtLeast(0.001f)
        val rawPitchRad = atan2(gz.toDouble(), horizMag.toDouble())
        val pitchDeg = Math.toDegrees(rawPitchRad).toFloat().coerceIn(-90f, 90f)

        return rollDeg to pitchDeg
    }

    fun updateLevelHysteresis(rollDeg: Float, wasLevel: Boolean): Boolean {
        val mag = abs(rollDeg)
        return if (wasLevel) mag <= LEVEL_EXIT_DEG else mag <= LEVEL_ENTER_DEG
    }
}

/**
 * Lifecycle-aware live horizon level state backed by TYPE_GRAVITY (with TYPE_ACCELEROMETER fallback).
 * Automatically registers/unregisters when [enabled] toggles so there is zero idle battery drain.
 */
@Composable
fun rememberHorizonLevelState(enabled: Boolean): State<HorizonLevelState> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(HorizonLevelState()) }

    DisposableEffect(context, enabled) {
        if (!enabled) {
            state.value = HorizonLevelState(hasSensor = false)
            onDispose { }
        } else {
            val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val displayManager = context.getSystemService(DisplayManager::class.java)
            val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

            if (sensorManager == null || sensor == null) {
                state.value = HorizonLevelState(hasSensor = false)
                onDispose { }
            } else {
                var filteredGx = 0f
                var filteredGy = 0f
                var filteredGz = 0f
                var initialized = false
                var wasLevel = false
                var lastEmitNs = 0L

                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        val alpha = if (sensor.type == Sensor.TYPE_GRAVITY) 0.25f else 0.14f
                        if (!initialized) {
                            filteredGx = event.values[0]
                            filteredGy = event.values[1]
                            filteredGz = event.values[2]
                            initialized = true
                        } else {
                            filteredGx += alpha * (event.values[0] - filteredGx)
                            filteredGy += alpha * (event.values[1] - filteredGy)
                            filteredGz += alpha * (event.values[2] - filteredGz)
                        }

                        // Throttle UI updates to ~30 Hz for smooth, low-overhead rendering
                        val nowNs = event.timestamp
                        if (lastEmitNs != 0L && (nowNs - lastEmitNs) < 33_000_000L) return
                        lastEmitNs = nowNs

                        val rotation = displayManager
                            ?.getDisplay(Display.DEFAULT_DISPLAY)
                            ?.rotation
                            ?: Surface.ROTATION_0
                        val (roll, pitch) = HorizonMath.computeRollPitch(
                            gx = filteredGx,
                            gy = filteredGy,
                            gz = filteredGz,
                            displayRotation = rotation,
                        )
                        val level = HorizonMath.updateLevelHysteresis(roll, wasLevel)
                        wasLevel = level
                        state.value = HorizonLevelState(
                            rollDeg = roll,
                            pitchDeg = pitch,
                            isLevel = level,
                            hasSensor = true,
                        )
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }

                sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
                onDispose {
                    sensorManager.unregisterListener(listener)
                }
            }
        }
    }

    return state
}
