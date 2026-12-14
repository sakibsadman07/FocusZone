package com.example.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

data class SensorTelemetry(
    val hasAccelerometer: Boolean = false,
    val hasLightSensor: Boolean = false,
    val hasProximitySensor: Boolean = false,
    val gravityX: Float = 0f,
    val gravityY: Float = 0f,
    val gravityZ: Float = 9.81f,
    val linearMotionMagnitude: Float = 0f,
    val pitchDeg: Float = 0f,
    val rollDeg: Float = 0f,
    /**
     * Angle from face-up flat:
     * 0° = flat face-up (gz = +9.81)
     * 90° = vertical edge
     * 180° = flat face-down (gz = -9.81)
     */
    val tiltDeg: Float = 0f,
    val isFaceDown: Boolean = false,
    val isFaceUp: Boolean = true,
    val isStill: Boolean = true,
    val ambientLux: Float? = null,
    val isProximityNear: Boolean = false
)

class FocusSensorMonitor(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gravitySensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val linearAccelSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val lightSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)
    private val proximitySensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)

    private val _telemetry = MutableStateFlow(
        SensorTelemetry(
            hasAccelerometer = accelerometer != null || gravitySensor != null,
            hasLightSensor = lightSensor != null,
            hasProximitySensor = proximitySensor != null
        )
    )
    val telemetry: StateFlow<SensorTelemetry> = _telemetry.asStateFlow()

    private var filteredGravity = floatArrayOf(0f, 0f, 9.81f)
    private var hasGravityFilterInitialized = false
    private var isListening = false

    fun start() {
        if (isListening) return
        isListening = true
        gravitySensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        linearAccelSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        lightSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        proximitySensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        if (!isListening) return
        isListening = false
        sensorManager.unregisterListener(this)
        hasGravityFilterInitialized = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_GRAVITY -> {
                updateOrientationFromGravity(event.values[0], event.values[1], event.values[2])
            }

            Sensor.TYPE_ACCELEROMETER -> {
                val ax = event.values[0]
                val ay = event.values[1]
                val az = event.values[2]

                if (!hasGravityFilterInitialized) {
                    filteredGravity[0] = ax
                    filteredGravity[1] = ay
                    filteredGravity[2] = az
                    hasGravityFilterInitialized = true
                } else {
                    val alpha = 0.80f
                    filteredGravity[0] = alpha * filteredGravity[0] + (1f - alpha) * ax
                    filteredGravity[1] = alpha * filteredGravity[1] + (1f - alpha) * ay
                    filteredGravity[2] = alpha * filteredGravity[2] + (1f - alpha) * az
                }

                if (gravitySensor == null) {
                    updateOrientationFromGravity(
                        filteredGravity[0],
                        filteredGravity[1],
                        filteredGravity[2]
                    )
                }

                if (linearAccelSensor == null) {
                    val lx = ax - filteredGravity[0]
                    val ly = ay - filteredGravity[1]
                    val lz = az - filteredGravity[2]
                    val mag = sqrt(lx * lx + ly * ly + lz * lz)
                    _telemetry.value = _telemetry.value.copy(
                        linearMotionMagnitude = mag,
                        isStill = mag < STILL_MOTION_THRESHOLD
                    )
                }
            }

            Sensor.TYPE_LINEAR_ACCELERATION -> {
                val lx = event.values[0]
                val ly = event.values[1]
                val lz = event.values[2]
                val mag = sqrt(lx * lx + ly * ly + lz * lz)
                _telemetry.value = _telemetry.value.copy(
                    linearMotionMagnitude = mag,
                    isStill = mag < STILL_MOTION_THRESHOLD
                )
            }

            Sensor.TYPE_LIGHT -> {
                _telemetry.value = _telemetry.value.copy(ambientLux = event.values[0])
            }

            Sensor.TYPE_PROXIMITY -> {
                val maxRange = event.sensor.maximumRange
                val isNear = event.values[0] < maxRange && event.values[0] < 3.5f
                _telemetry.value = _telemetry.value.copy(isProximityNear = isNear)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun updateOrientationFromGravity(gx: Float, gy: Float, gz: Float) {
        val gMag = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(0.01f)
        // +Z is face-up (0°), -Z is face-down (180°)
        val normalizedUp = (gz / gMag).coerceIn(-1f, 1f)
        val tiltDeg = (acos(normalizedUp) * 180.0 / PI).toFloat()
        val pitch = (atan2(gy.toDouble(), hypot(gx.toDouble(), gz.toDouble())) * 180.0 / PI).toFloat()
        val roll = (atan2(gx.toDouble(), gz.toDouble()) * 180.0 / PI).toFloat()

        // Primary face-down criterion: z-axis gravity below -7 m/s² OR tilt > 140°
        val faceDown = gz < FACE_DOWN_GZ_THRESHOLD || tiltDeg > FACE_DOWN_TILT_THRESHOLD
        val faceUp = gz > 2.4f || tiltDeg < 75f

        _telemetry.value = _telemetry.value.copy(
            gravityX = gx,
            gravityY = gy,
            gravityZ = gz,
            pitchDeg = pitch,
            rollDeg = roll,
            tiltDeg = tiltDeg,
            isFaceDown = faceDown,
            isFaceUp = faceUp
        )
    }

    companion object {
        const val FACE_DOWN_GZ_THRESHOLD = -7.0f
        const val FACE_DOWN_TILT_THRESHOLD = 140f
        const val STILL_MOTION_THRESHOLD = 1.5f
        const val VIOLATION_MOTION_THRESHOLD = 2.3f
    }
}
