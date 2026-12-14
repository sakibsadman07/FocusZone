package com.example.sensors

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

class FeedbackEngine(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun playTapHaptic() {
        vibrateOneShot(22L, 90)
    }

    fun playLockFeedback() {
        vibrateWaveform(longArrayOf(0, 45, 55, 70), intArrayOf(0, 160, 0, 220))
        scope.launch {
            playToneSequence(
                notes = listOf(523.25 to 110, 659.25 to 170),
                volume = 0.22
            )
        }
    }

    fun playViolationFeedback() {
        vibrateWaveform(longArrayOf(0, 120, 70, 160), intArrayOf(0, 240, 0, 255))
        scope.launch {
            playToneSequence(
                notes = listOf(349.23 to 130, 261.63 to 200),
                volume = 0.28
            )
        }
    }

    fun playCompleteFeedback() {
        vibrateWaveform(
            longArrayOf(0, 50, 60, 60, 60, 110),
            intArrayOf(0, 150, 0, 190, 0, 240)
        )
        scope.launch {
            playToneSequence(
                notes = listOf(523.25 to 110, 659.25 to 110, 783.99 to 240),
                volume = 0.24
            )
        }
    }

    private fun vibrateOneShot(durationMs: Long, amplitude: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = if (v.hasAmplitudeControl()) amplitude else VibrationEffect.DEFAULT_AMPLITUDE
                v.vibrate(VibrationEffect.createOneShot(durationMs, amp))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(durationMs)
            }
        } catch (_: Throwable) {
        }
    }

    private fun vibrateWaveform(timings: LongArray, amplitudes: IntArray) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (v.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(timings, amplitudes, -1)
                } else {
                    VibrationEffect.createWaveform(timings, -1)
                }
                v.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(timings, -1)
            }
        } catch (_: Throwable) {
        }
    }

    private fun playToneSequence(notes: List<Pair<Double, Int>>, volume: Double) {
        val sampleRate = 22050
        val gapMs = 24
        val totalMs = notes.sumOf { it.second + gapMs }
        val totalSamples = (sampleRate * totalMs) / 1000
        if (totalSamples <= 0) return

        val pcm = ShortArray(totalSamples)
        var offset = 0

        for ((freqHz, durationMs) in notes) {
            val count = (sampleRate * durationMs) / 1000
            val fadeSamples = (sampleRate * 18) / 1000
            for (i in 0 until count) {
                if (offset + i >= totalSamples) break
                val envIn = if (i < fadeSamples) i.toDouble() / fadeSamples else 1.0
                val envOut = if (i > count - fadeSamples) (count - i).toDouble() / fadeSamples else 1.0
                val env = minOf(envIn, envOut).coerceIn(0.0, 1.0)
                val sample = sin(2.0 * PI * freqHz * i / sampleRate) * env * volume
                pcm[offset + i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            offset += count + (sampleRate * gapMs) / 1000
        }

        try {
            val minBuffer = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(pcm.size * 2)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuffer)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep(totalMs.toLong() + 120L)
            track.stop()
            track.release()
        } catch (_: Throwable) {
        }
    }
}
