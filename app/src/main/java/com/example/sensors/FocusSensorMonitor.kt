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
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sign
import kotlin.math.sqrt

data class SensorTelemetry(
    val hasAccelerometer: Boolean = false,
    val sensorPermissionState: String = "Checking...",
    val hasReceivedReading: Boolean = false,
    val rawX: Float = 0f,
    val rawY: Float = 0f,
    val rawZ: Float = 0f,
    val tiltDeg: Float = 0f,
    val faceUpBaselineZ: Float? = null,
    val linearDelta: Float = 0f,
    val pitchDeg: Float = 0f,
    val rollDeg: Float = 0f,
    val isFaceDown: Boolean = false,
    val isFaceUp: Boolean = false
)

class FocusSensorMonitor(
    context: Context,
    private val onError: (String) -> Unit = {}
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val fallbackGravity: Sensor? = if (accelerometer == null) {
        sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    } else {
        null
    }
    private val activeSensor: Sensor? = accelerometer ?: fallbackGravity

    private val _telemetry = MutableStateFlow(
        SensorTelemetry(
            hasAccelerometer = activeSensor != null,
            sensorPermissionState = if (activeSensor != null) "Granted (Android SensorManager)" else "Unavailable (No accelerometer)"
        )
    )
    val telemetry: StateFlow<SensorTelemetry> = _telemetry.asStateFlow()

    private var prevX: Float? = null
    private var prevY: Float? = null
    private var prevZ: Float? = null
    private var faceUpBaselineZ: Float? = null
    private var isListening = false

    fun resetCalibration() {
        faceUpBaselineZ = null
        prevX = null
        prevY = null
        prevZ = null
        _telemetry.value = _telemetry.value.copy(
            faceUpBaselineZ = null,
            hasReceivedReading = false,
            isFaceDown = false,
            isFaceUp = false,
            linearDelta = 0f
        )
    }

    fun start() {
        if (isListening) return
        val manager = sensorManager
        val sensor = activeSensor
        if (manager == null || sensor == null) {
            _telemetry.value = _telemetry.value.copy(
                hasAccelerometer = false,
                sensorPermissionState = "Unavailable / Blocked"
            )
            onError("Accelerometer sensor unavailable on this device or preview.")
            return
        }

        try {
            val registered = manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
            isListening = registered
            _telemetry.value = _telemetry.value.copy(
                hasAccelerometer = true,
                sensorPermissionState = if (registered) "Granted (Active)" else "Denied / Failed to register"
            )
            if (!registered) {
                onError("SensorManager.registerListener returned false for accelerometer.")
            }
        } catch (t: Throwable) {
            isListening = false
            _telemetry.value = _telemetry.value.copy(
                sensorPermissionState = "Error: ${t.javaClass.simpleName}"
            )
            onError("Failed to start accelerometer: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    fun stop() {
        if (!isListening) return
        isListening = false
        try {
            sensorManager?.unregisterListener(this)
        } catch (t: Throwable) {
            onError("Failed to stop accelerometer: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        try {
            val x = event.values.getOrNull(0) ?: return
            val y = event.values.getOrNull(1) ?: return
            val z = event.values.getOrNull(2) ?: return

            // Compute sample-to-sample movement delta for violation detection
            val delta = if (prevX != null && prevY != null && prevZ != null) {
                val dx = x - prevX!!
                val dy = y - prevY!!
                val dz = z - prevZ!!
                sqrt(dx * dx + dy * dy + dz * dz)
            } else {
                0f
            }
            prevX = x
            prevY = y
            prevZ = z

            // Auto-calibrate face-up baseline once on Place Zone while phone is steady and face-up
            if (faceUpBaselineZ == null && abs(z) > BASELINE_CAPTURE_MIN_Z && delta < 2.0f) {
                faceUpBaselineZ = z
            }

            val gMag = sqrt(x * x + y * y + z * z).coerceAtLeast(0.01f)
            val normalizedZ = (z / gMag).coerceIn(-1f, 1f)
            val tiltDeg = (acos(normalizedZ) * 180.0 / PI).toFloat()

            val pitchDeg = (kotlin.math.atan2(y.toDouble(), kotlin.math.hypot(x.toDouble(), z.toDouble())) * 180.0 / PI).toFloat()
            val rollDeg = (kotlin.math.atan2(x.toDouble(), z.toDouble()) * 180.0 / PI).toFloat()

            val isFaceDown = evaluateFaceDown(z = z, baselineZ = faceUpBaselineZ)
            val isFaceUp = evaluateFaceUp(z = z, baselineZ = faceUpBaselineZ)

            _telemetry.value = _telemetry.value.copy(
                hasAccelerometer = true,
                sensorPermissionState = "Granted (Active)",
                hasReceivedReading = true,
                rawX = x,
                rawY = y,
                rawZ = z,
                tiltDeg = tiltDeg,
                faceUpBaselineZ = faceUpBaselineZ,
                linearDelta = delta,
                pitchDeg = pitchDeg,
                rollDeg = rollDeg,
                isFaceDown = isFaceDown,
                isFaceUp = isFaceUp
            )
        } catch (t: Throwable) {
            onError("Sensor read error: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        const val FACE_DOWN_Z_THRESHOLD = -6.0f
        const val FLIPPED_ABS_Z_THRESHOLD = 6.0f
        const val BASELINE_CAPTURE_MIN_Z = 4.0f
        const val VIOLATION_DELTA_THRESHOLD = 2.8f

        /**
         * Primary face-down check:
         * 1. Standard Android accelerometer z < -6.0 m/s^2, OR
         * 2. Sign flipped compared to the auto-calibrated face-up baseline with |z| > 6.0 m/s^2.
         */
        fun evaluateFaceDown(z: Float, baselineZ: Float?): Boolean {
            if (z < FACE_DOWN_Z_THRESHOLD) return true
            if (baselineZ != null && abs(baselineZ) > BASELINE_CAPTURE_MIN_Z) {
                val flipped = sign(z) != sign(baselineZ) && sign(z) != 0f
                if (flipped && abs(z) > FLIPPED_ABS_Z_THRESHOLD) {
                    return true
                }
            }
            return false
        }

        fun evaluateFaceUp(z: Float, baselineZ: Float?): Boolean {
            if (baselineZ != null && abs(baselineZ) > BASELINE_CAPTURE_MIN_Z) {
                return sign(z) == sign(baselineZ) && abs(z) > 4.5f
            }
            return z > 4.5f
        }
    }
}
