package com.example.system

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

enum class FocusSoundscape(
    val key: String,
    val label: String,
    val isPrimeOnly: Boolean
) {
    SILENT("silent", "Silent", false),
    SOFT_RAIN("rain", "Soft Rain", true),
    BROWN_NOISE("brown", "Brown Noise", true),
    FOREST_WIND("wind", "Forest Wind", true),
    FOCUS_HUM("hum", "40Hz Focus", true)
}

/**
 * Lightweight, zero-bloat procedural ambient study soundscape synthesizer for FocusGrove Prime.
 * Uses Android AudioTrack directly on Dispatchers.Default with clean start/stop lifecycle.
 */
object FocusAmbientAudioEngine {

    private const val SAMPLE_RATE = 22050
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playJob: Job? = null
    private var activeSoundscape: FocusSoundscape = FocusSoundscape.SILENT

    fun start(soundscape: FocusSoundscape) {
        if (soundscape == FocusSoundscape.SILENT) {
            stop()
            return
        }
        if (activeSoundscape == soundscape && playJob?.isActive == true) return
        stop()
        activeSoundscape = soundscape

        playJob = engineScope.launch {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Exception) {
                return@launch
            }

            val chunk = ShortArray(2048)
            var brownState = 0.0
            var rainLp = 0.0
            var windLp = 0.0
            var phase = 0.0
            var lfoPhase = 0.0
            val rng = Random(System.currentTimeMillis())

            try {
                track.play()
                while (isActive) {
                    for (i in chunk.indices) {
                        val sample = when (soundscape) {
                            FocusSoundscape.SILENT -> 0.0

                            FocusSoundscape.BROWN_NOISE -> {
                                val white = rng.nextDouble(-1.0, 1.0)
                                brownState = (brownState + 0.03 * white) / 1.03
                                (brownState * 3.8).coerceIn(-0.45, 0.45)
                            }

                            FocusSoundscape.SOFT_RAIN -> {
                                val white = rng.nextDouble(-1.0, 1.0)
                                rainLp = rainLp * 0.86 + white * 0.14
                                val droplet = if (rng.nextInt(1800) == 0) rng.nextDouble(-0.22, 0.22) else 0.0
                                ((rainLp * 1.4) + droplet).coerceIn(-0.42, 0.42)
                            }

                            FocusSoundscape.FOREST_WIND -> {
                                lfoPhase += 2.0 * PI * 0.14 / SAMPLE_RATE
                                val swell = 0.45 + 0.55 * (0.5 + 0.5 * sin(lfoPhase))
                                val white = rng.nextDouble(-1.0, 1.0)
                                windLp = windLp * 0.96 + white * 0.04
                                (windLp * 4.5 * swell).coerceIn(-0.45, 0.45)
                            }

                            FocusSoundscape.FOCUS_HUM -> {
                                // Gentle 160 Hz carrier softly amplitude-modulated at 40 Hz + light pink cushion
                                phase += 2.0 * PI * 160.0 / SAMPLE_RATE
                                lfoPhase += 2.0 * PI * 40.0 / SAMPLE_RATE
                                val white = rng.nextDouble(-1.0, 1.0)
                                brownState = (brownState + 0.025 * white) / 1.025
                                val tone = sin(phase) * (0.65 + 0.35 * sin(lfoPhase)) * 0.14
                                (tone + brownState * 1.6).coerceIn(-0.40, 0.40)
                            }
                        }
                        chunk[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(
                            Short.MIN_VALUE.toInt(),
                            Short.MAX_VALUE.toInt()
                        ).toShort()
                    }
                    track.write(chunk, 0, chunk.size)
                }
            } catch (_: Exception) {
                // Clean exit on interruption or audio focus loss
            } finally {
                try {
                    track.pause()
                    track.flush()
                    track.release()
                } catch (_: Exception) {
                    // Ignore release error
                }
            }
        }
    }

    fun stop() {
        activeSoundscape = FocusSoundscape.SILENT
        playJob?.cancel()
        playJob = null
    }
}
