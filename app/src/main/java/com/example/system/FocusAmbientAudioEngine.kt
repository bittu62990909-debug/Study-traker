package com.example.system

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

enum class FocusSoundscape(
    val key: String,
    val label: String,
    val subtitle: String,
    val isPrimeOnly: Boolean
) {
    SILENT("silent", "Silent", "Quiet distraction-free focus", false),
    SOFT_RAIN("rain", "Soft Rain", "Stereo rainfall & soothing water drops", false),
    BROWN_NOISE("brown", "Brown Noise", "Warm deep hush that blocks room chatter", true),
    FOREST_WIND("wind", "Forest Wind", "Gentle stereo breeze through pine trees", true),
    FOREST_STREAM("stream", "Forest Stream", "Calming woodland brook ripples", true),
    FOCUS_HUM("hum", "40Hz Focus", "Stereo 40Hz gamma binaural study waves", true)
}

/**
 * Studio-quality 44.1 kHz Stereo procedural ambient soundscape engine for FocusGrove.
 *
 * Key engineering improvements:
 * - Single serialized audio worker (limitedParallelism(1)) so rapid switching never overlaps AudioTracks.
 * - Proper Android AudioFocus management with gentle ducking & clean release.
 * - Smooth fade-in/fade-out envelopes eliminating start/stop clicks and pops.
 * - True stereo 44.1 kHz synthesis (Paul Kellet pink noise, damped resonant raindrop pings,
 *   state-variable resonant forest wind, babbling brook, and true 40 Hz stereo binaural beats).
 */
@OptIn(ExperimentalCoroutinesApi::class)
object FocusAmbientAudioEngine {

    private const val SAMPLE_RATE = 44100
    private const val CHANNELS = 2
    private const val FRAMES_PER_CHUNK = 1024 // ~23ms latency for responsive volume/stop

    private val audioDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val engineScope = CoroutineScope(SupervisorJob() + audioDispatcher)

    private val _activeSoundscape = MutableStateFlow(FocusSoundscape.SILENT)
    val activeSoundscape: StateFlow<FocusSoundscape> = _activeSoundscape.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _volume = MutableStateFlow(0.78f)
    val volume: StateFlow<Float> = _volume.asStateFlow()

    @Volatile
    private var stopSignal = false

    @Volatile
    private var duckMultiplier = 1.0f

    @Volatile
    private var pausedByAudioFocus = false

    private var playJob: Job? = null
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                stop()
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                pausedByAudioFocus = true
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                duckMultiplier = 0.25f
            }

            AudioManager.AUDIOFOCUS_GAIN -> {
                pausedByAudioFocus = false
                duckMultiplier = 1.0f
            }
        }
    }

    fun setVolume(newVolume: Float) {
        _volume.value = newVolume.coerceIn(0.05f, 1.0f)
    }

    fun start(
        soundscape: FocusSoundscape,
        context: Context? = null,
        initialVolume: Float? = null
    ) {
        if (initialVolume != null) {
            _volume.value = initialVolume.coerceIn(0.05f, 1.0f)
        }
        if (soundscape == FocusSoundscape.SILENT) {
            stop()
            return
        }
        if (_activeSoundscape.value == soundscape && _isPlaying.value && playJob?.isActive == true && !stopSignal) {
            return
        }

        stopSignal = true
        playJob?.cancel()
        _activeSoundscape.value = soundscape
        _isPlaying.value = true
        pausedByAudioFocus = false
        duckMultiplier = 1.0f

        val appContext = context?.applicationContext
        playJob = engineScope.launch {
            stopSignal = false
            requestAudioFocus(appContext)

            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(FRAMES_PER_CHUNK * CHANNELS * 2 * 2)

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
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Exception) {
                _isPlaying.value = false
                abandonAudioFocus()
                return@launch
            }

            val pcm = ShortArray(FRAMES_PER_CHUNK * CHANNELS)
            val rngL = Random(System.nanoTime())
            val rngR = Random(System.nanoTime() xor 0x5A5A5A5AL)

            // Stereo Paul Kellet pink-noise filter states
            val pinkL = PinkNoiseFilter()
            val pinkR = PinkNoiseFilter()

            // Stereo brown-noise integrators & smoothers
            var brownL = 0.0
            var brownR = 0.0
            var warmLpL = 0.0
            var warmLpR = 0.0

            // Raindrop voice pool (damped resonant sine drops)
            val drops = Array(6) { DropletVoice() }

            // Forest wind resonant state-variable filters (L & R)
            var windLpL = 0.0
            var windBpL = 0.0
            var windLpR = 0.0
            var windBpR = 0.0
            var gustPhaseL = rngL.nextDouble(0.0, 2.0 * PI)
            var gustPhaseR = rngR.nextDouble(0.0, 2.0 * PI)

            // Stream bubble voices & water shimmer
            val bubbles = Array(5) { DropletVoice() }
            var streamLpL = 0.0
            var streamLpR = 0.0
            var streamLfo = 0.0

            // 40Hz Binaural Focus phases (Left 200Hz / Right 240Hz = 40Hz stereo beat)
            var binPhaseL1 = 0.0
            var binPhaseR1 = 0.0
            var binPhaseL2 = 0.0
            var binPhaseR2 = 0.0
            var padBreathPhase = 0.0

            // Envelope & smoothed gain (prevents any clicks/pops)
            var fadeEnv = 0.0
            val fadeInStep = 1.0 / (SAMPLE_RATE * 0.35) // 350ms smooth fade-in
            var smoothedGain = _volume.value.toDouble()

            try {
                track.play()
                while (isActive && !stopSignal) {
                    val targetGain = if (pausedByAudioFocus) 0.0 else (_volume.value * duckMultiplier).toDouble()

                    for (frame in 0 until FRAMES_PER_CHUNK) {
                        if (fadeEnv < 1.0) {
                            fadeEnv = (fadeEnv + fadeInStep).coerceAtMost(1.0)
                        }
                        // Smooth volume transitions per-sample (zero zipper noise)
                        smoothedGain += (targetGain - smoothedGain) * 0.0015
                        val master = fadeEnv * smoothedGain

                        var outL = 0.0
                        var outR = 0.0

                        when (soundscape) {
                            FocusSoundscape.SILENT -> Unit

                            FocusSoundscape.SOFT_RAIN -> {
                                val pL = pinkL.next(rngL.nextDouble(-1.0, 1.0))
                                val pR = pinkR.next(rngR.nextDouble(-1.0, 1.0))
                                // Warm low-pass rain canopy bed
                                warmLpL = warmLpL * 0.84 + pL * 0.16
                                warmLpR = warmLpR * 0.84 + pR * 0.16
                                // Gentle high shimmer for rain hiss
                                var rainL = warmLpL * 0.52 + pL * 0.14
                                var rainR = warmLpR * 0.52 + pR * 0.14

                                // Trigger smooth damped water droplets occasionally
                                if (rngL.nextInt(2600) == 0) {
                                    val voice = drops.firstOrNull { !it.active }
                                    voice?.trigger(
                                        freqHz = rngL.nextDouble(780.0, 2250.0),
                                        decayRate = exp(-1.0 / (SAMPLE_RATE * rngL.nextDouble(0.018, 0.048))),
                                        amp = rngL.nextDouble(0.08, 0.22),
                                        pan = rngL.nextDouble(-0.85, 0.85)
                                    )
                                }
                                for (v in drops) {
                                    if (v.active) {
                                        val s = v.nextSample()
                                        rainL += s * v.gainL
                                        rainR += s * v.gainR
                                    }
                                }
                                outL = tanh(rainL * 1.45) * 0.82
                                outR = tanh(rainR * 1.45) * 0.82
                            }

                            FocusSoundscape.BROWN_NOISE -> {
                                val wL = rngL.nextDouble(-1.0, 1.0)
                                val wR = rngR.nextDouble(-1.0, 1.0)
                                brownL = (brownL + 0.022 * wL) * 0.992
                                brownR = (brownR + 0.022 * wR) * 0.992
                                // Gentle warmth filter + subtle stereo cross-blend for natural width
                                warmLpL = warmLpL * 0.82 + brownL * 0.18
                                warmLpR = warmLpR * 0.82 + brownR * 0.18
                                val mixL = warmLpL * 0.82 + warmLpR * 0.18
                                val mixR = warmLpR * 0.82 + warmLpL * 0.18
                                outL = tanh(mixL * 5.8) * 0.85
                                outR = tanh(mixR * 5.8) * 0.85
                            }

                            FocusSoundscape.FOREST_WIND -> {
                                gustPhaseL += 2.0 * PI * 0.072 / SAMPLE_RATE
                                gustPhaseR += 2.0 * PI * 0.108 / SAMPLE_RATE
                                val gustL = 0.5 + 0.5 * sin(gustPhaseL)
                                val gustR = 0.5 + 0.5 * sin(gustPhaseR)

                                // Sweep cutoff smoothly between 180Hz and 780Hz for pine-canopy whoosh
                                val fL = (2.0 * sin(PI * (190.0 + gustL * 520.0) / SAMPLE_RATE)).coerceIn(0.01, 0.35)
                                val fR = (2.0 * sin(PI * (210.0 + gustR * 500.0) / SAMPLE_RATE)).coerceIn(0.01, 0.35)
                                val q = 0.32

                                val srcL = pinkL.next(rngL.nextDouble(-1.0, 1.0))
                                val srcR = pinkR.next(rngR.nextDouble(-1.0, 1.0))

                                val hpL = srcL - windLpL - q * windBpL
                                windBpL += fL * hpL
                                windLpL += fL * windBpL

                                val hpR = srcR - windLpR - q * windBpR
                                windBpR += fR * hpR
                                windLpR += fR * windBpR

                                // Soft leaf rustle + resonant wind swell
                                val swellL = (windBpL * (0.55 + 0.65 * gustL) + srcL * 0.12 * gustL)
                                val swellR = (windBpR * (0.55 + 0.65 * gustR) + srcR * 0.12 * gustR)
                                outL = tanh(swellL * 1.4) * 0.82
                                outR = tanh(swellR * 1.4) * 0.82
                            }

                            FocusSoundscape.FOREST_STREAM -> {
                                streamLfo += 2.0 * PI * 0.22 / SAMPLE_RATE
                                val ripple = 0.72 + 0.28 * sin(streamLfo)
                                val pL = pinkL.next(rngL.nextDouble(-1.0, 1.0))
                                val pR = pinkR.next(rngR.nextDouble(-1.0, 1.0))

                                // Band-sculpted flowing brook bed
                                streamLpL = streamLpL * 0.76 + pL * 0.24
                                streamLpR = streamLpR * 0.76 + pR * 0.24
                                var brookL = (streamLpL * 0.62 + (pL - streamLpL) * 0.28) * ripple
                                var brookR = (streamLpR * 0.62 + (pR - streamLpR) * 0.28) * (1.44 - ripple)

                                // Soft bubbling pebble resonances
                                if (rngL.nextInt(1400) == 0) {
                                    val voice = bubbles.firstOrNull { !it.active }
                                    voice?.trigger(
                                        freqHz = rngL.nextDouble(420.0, 1180.0),
                                        decayRate = exp(-1.0 / (SAMPLE_RATE * rngL.nextDouble(0.025, 0.065))),
                                        amp = rngL.nextDouble(0.06, 0.16),
                                        pan = rngL.nextDouble(-0.8, 0.8),
                                        pitchGlide = 1.00018 // Gentle upward bubble chirp!
                                    )
                                }
                                for (b in bubbles) {
                                    if (b.active) {
                                        val s = b.nextSample()
                                        brookL += s * b.gainL
                                        brookR += s * b.gainR
                                    }
                                }
                                outL = tanh(brookL * 1.55) * 0.82
                                outR = tanh(brookR * 1.55) * 0.82
                            }

                            FocusSoundscape.FOCUS_HUM -> {
                                // True Stereo 40 Hz Gamma Binaural Beats:
                                // Left: 200 Hz fundamental + 300 Hz gentle fifth
                                // Right: 240 Hz fundamental + 360 Hz gentle fifth (40 Hz perceived beat)
                                binPhaseL1 += 2.0 * PI * 200.0 / SAMPLE_RATE
                                binPhaseR1 += 2.0 * PI * 240.0 / SAMPLE_RATE
                                binPhaseL2 += 2.0 * PI * 300.0 / SAMPLE_RATE
                                binPhaseR2 += 2.0 * PI * 360.0 / SAMPLE_RATE
                                padBreathPhase += 2.0 * PI * 0.12 / SAMPLE_RATE

                                if (binPhaseL1 > 2.0 * PI) binPhaseL1 -= 2.0 * PI
                                if (binPhaseR1 > 2.0 * PI) binPhaseR1 -= 2.0 * PI
                                if (binPhaseL2 > 2.0 * PI) binPhaseL2 -= 2.0 * PI
                                if (binPhaseR2 > 2.0 * PI) binPhaseR2 -= 2.0 * PI

                                val breath = 0.86 + 0.14 * sin(padBreathPhase)
                                val toneL = (sin(binPhaseL1) * 0.34 + sin(binPhaseL2) * 0.10) * breath
                                val toneR = (sin(binPhaseR1) * 0.34 + sin(binPhaseR2) * 0.10) * breath

                                // Silky low-pass pink noise cushion underneath so it feels warm & organic
                                val pL = pinkL.next(rngL.nextDouble(-1.0, 1.0))
                                val pR = pinkR.next(rngR.nextDouble(-1.0, 1.0))
                                warmLpL = warmLpL * 0.90 + pL * 0.10
                                warmLpR = warmLpR * 0.90 + pR * 0.10

                                outL = tanh((toneL + warmLpL * 0.38) * 1.15) * 0.82
                                outR = tanh((toneR + warmLpR * 0.38) * 1.15) * 0.82
                            }
                        }

                        val idx = frame * 2
                        pcm[idx] = (outL * master * Short.MAX_VALUE).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        pcm[idx + 1] = (outR * master * Short.MAX_VALUE).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    }

                    val written = track.write(pcm, 0, pcm.size, AudioTrack.WRITE_BLOCKING)
                    if (written < 0) break
                }

                // Quick 20ms smooth fade-out buffer before releasing to prevent speaker click
                if (fadeEnv > 0.01) {
                    val fadeFrames = (FRAMES_PER_CHUNK / 2).coerceAtLeast(128)
                    val tail = ShortArray(fadeFrames * CHANNELS)
                    val lastL = pcm[(FRAMES_PER_CHUNK - 1) * 2].toDouble()
                    val lastR = pcm[(FRAMES_PER_CHUNK - 1) * 2 + 1].toDouble()
                    for (f in 0 until fadeFrames) {
                        val mult = 0.5 * (1.0 + cos(PI * f / fadeFrames))
                        tail[f * 2] = (lastL * mult).toInt().toShort()
                        tail[f * 2 + 1] = (lastR * mult).toInt().toShort()
                    }
                    runCatching { track.write(tail, 0, tail.size, AudioTrack.WRITE_NON_BLOCKING) }
                }
            } catch (_: Exception) {
                // Clean exit on cancellation or device audio route change
            } finally {
                runCatching {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.pause()
                    }
                    track.flush()
                    track.release()
                }
                if (stopSignal) {
                    _isPlaying.value = false
                    abandonAudioFocus()
                }
            }
        }
    }

    fun stop() {
        stopSignal = true
        _isPlaying.value = false
        playJob?.cancel()
        playJob = null
        abandonAudioFocus()
    }

    private fun requestAudioFocus(context: Context?) {
        if (context == null) return
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        audioManager = manager
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setOnAudioFocusChangeListener(focusChangeListener)
                    .build()
                focusRequest = req
                manager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                manager.requestAudioFocus(
                    focusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
            }
        }
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { manager.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                manager.abandonAudioFocus(focusChangeListener)
            }
        }
    }

    /**
     * Paul Kellet 7-pole pink noise filter (-3 dB/octave), giving natural warm rainfall & forest air.
     */
    private class PinkNoiseFilter {
        private var b0 = 0.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var b3 = 0.0
        private var b4 = 0.0
        private var b5 = 0.0
        private var b6 = 0.0

        fun next(white: Double): Double {
            b0 = 0.99886 * b0 + white * 0.0555179
            b1 = 0.99332 * b1 + white * 0.0750759
            b2 = 0.96900 * b2 + white * 0.1538520
            b3 = 0.86650 * b3 + white * 0.3104856
            b4 = 0.55000 * b4 + white * 0.5329522
            b5 = -0.7616 * b5 - white * 0.0168980
            val pink = b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362
            b6 = white * 0.115926
            return pink * 0.11
        }
    }

    /**
     * Smooth exponentially-decaying resonant sine voice for realistic raindrops & brook bubbles.
     */
    private class DropletVoice {
        var active = false
        var gainL = 0.7
        var gainR = 0.7
        private var phase = 0.0
        private var phaseInc = 0.0
        private var env = 0.0
        private var decay = 0.999
        private var glide = 1.0

        fun trigger(
            freqHz: Double,
            decayRate: Double,
            amp: Double,
            pan: Double,
            pitchGlide: Double = 1.0
        ) {
            active = true
            phase = 0.0
            phaseInc = 2.0 * PI * freqHz / SAMPLE_RATE
            env = amp
            decay = decayRate
            glide = pitchGlide
            val angle = (pan.coerceIn(-1.0, 1.0) + 1.0) * PI * 0.25
            gainL = cos(angle)
            gainR = sin(angle)
        }

        fun nextSample(): Double {
            if (!active) return 0.0
            val s = sin(phase) * env
            phase += phaseInc
            phaseInc *= glide
            env *= decay
            if (env < 0.0005) {
                active = false
            }
            return s
        }
    }
}
