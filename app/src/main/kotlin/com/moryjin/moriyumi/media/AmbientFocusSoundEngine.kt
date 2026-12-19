package com.moryjin.moriyumi.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import androidx.annotation.RawRes
import com.moryjin.moriyumi.R
import com.moryjin.moriyumi.core.data.AmbientSoundKind
import com.moryjin.moriyumi.core.data.SoundscapeLayer
import com.moryjin.moriyumi.core.data.VaelithAmbientSynthesizer
import com.moryjin.moriyumi.core.data.VaelithSoundscapeMixer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class AmbientSoundPreset(
    val labelAr: String,
    val emoji: String,
    val kind: AmbientSoundKind,
    @RawRes val rawResId: Int? = null,
) {
    OFF("صامت", "🔇", AmbientSoundKind.OFF, null),
    VINTAGE_AC("مكيف قديم", "❄️", AmbientSoundKind.VINTAGE_AC, null),
    SOFT_RAIN("مطر ناعم", "🌧️", AmbientSoundKind.SOFT_RAIN, R.raw.ambient_soft_rain),
    OCEAN_WAVES("أمواج البحر", "🌊", AmbientSoundKind.OCEAN_WAVES, R.raw.ambient_ocean_waves),
    NIGHT_WIND("رياح هادئة", "🍃", AmbientSoundKind.NIGHT_WIND, R.raw.ambient_night_wind),
    THUNDERSTORM("مطر ورعد بعيد", "⛈️", AmbientSoundKind.THUNDERSTORM, R.raw.ambient_thunderstorm),
    FIREPLACE("موقد نار دافئ", "🔥", AmbientSoundKind.FIREPLACE, null),
    FOREST_NIGHT("غابة ليلية", "🌲", AmbientSoundKind.FOREST_NIGHT, R.raw.ambient_forest_night),
    COZY_CAFE("مقهى دافئ", "☕", AmbientSoundKind.COZY_CAFE, R.raw.ambient_cozy_cafe),
    MEDITATION_DRONE("أوتار تأمل هادئة", "🎵", AmbientSoundKind.MEDITATION_DRONE, R.raw.ambient_meditation_drone),
    BROWN_NOISE("ضوضاء بنية دافئة", "🟤", AmbientSoundKind.BROWN_NOISE, R.raw.ambient_brown_noise),
    CEILING_FAN("مروحة سقف", "🌀", AmbientSoundKind.CEILING_FAN, null),
    NIGHT_TRAIN("قطار ليلي", "🚆", AmbientSoundKind.NIGHT_TRAIN, null),
    QUIET_TYPEWRITER("آلة كاتبة هادئة", "⌨️", AmbientSoundKind.QUIET_TYPEWRITER, null),
}

/**
 * 100% Offline Studio Focus Sound Engine.
 *
 * Primary path: plays real, seamlessly crossfaded, loudness-normalized (-18 LUFS)
 * nature & studio OGG Vorbis loops bundled in `res/raw/` via hardware-decoded [MediaPlayer]
 * with a gentle 320 ms fade-in ramp (zero static, zero CPU burn, zero network permission).
 *
 * Automatic fallback: streams warm stereo PCM via [VaelithAmbientSynthesizer] & [AudioTrack]
 * if invoked without a Context or if platform media playback is unavailable.
 */
class AmbientFocusSoundEngine(
    private val context: Context? = null,
) {
    private val _activePreset = MutableStateFlow(AmbientSoundPreset.OFF)
    val activePreset: StateFlow<AmbientSoundPreset> = _activePreset.asStateFlow()

    private val _activeMixLayers = MutableStateFlow<List<SoundscapeLayer>>(emptyList())
    val activeMixLayers: StateFlow<List<SoundscapeLayer>> = _activeMixLayers.asStateFlow()

    private val _sleepRemainingSec = MutableStateFlow<Int?>(null)
    val sleepRemainingSec: StateFlow<Int?> = _sleepRemainingSec.asStateFlow()

    private val lock = Any()
    private var playJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null
    private var track: AudioTrack? = null

    fun selectPreset(scope: CoroutineScope, preset: AmbientSoundPreset) {
        stop()
        if (preset == AmbientSoundPreset.OFF) return
        _activePreset.value = preset
        _activeMixLayers.value = listOf(SoundscapeLayer(preset.kind, 0.85f))

        val appCtx = context?.applicationContext
        val resId = preset.rawResId
        if (appCtx != null && resId != null && startRealAudioLoop(scope, appCtx, preset, resId)) {
            return
        }
        startSynthesizerFallback(scope, preset)
    }

    /**
     * VÆLITH 1.2 «NEON» — Starts up to 3 simultaneous offline soundscape layers with optional sleep fade-out timer.
     */
    fun setMixLayers(
        scope: CoroutineScope,
        layers: List<SoundscapeLayer>,
        masterVolume: Float = 0.86f,
        sleepTimerMinutes: Int? = null,
    ) {
        stop()
        val effective = layers
            .filter { it.kind != AmbientSoundKind.OFF && it.volume > 0.01f }
            .take(VaelithSoundscapeMixer.MAX_LAYERS)
        if (effective.isEmpty()) return

        _activeMixLayers.value = effective
        val primaryPreset = AmbientSoundPreset.entries.firstOrNull { it.kind == effective.first().kind }
            ?: AmbientSoundPreset.VINTAGE_AC
        _activePreset.value = primaryPreset

        val sleepTotalSec = sleepTimerMinutes?.takeIf { it > 0 }?.times(60)
        _sleepRemainingSec.value = sleepTotalSec

        val sampleRate = VaelithAmbientSynthesizer.DEFAULT_SAMPLE_RATE
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(8192)
        val bufferBytes = (minBuf * 3).coerceAtLeast(16_384)
        val audioTrack = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build(),
                )
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: run {
            stop()
            return
        }

        val released = java.util.concurrent.atomic.AtomicBoolean(false)
        fun releaseTrackOnce() {
            if (released.compareAndSet(false, true)) {
                runCatching { audioTrack.pause() }
                runCatching { audioTrack.flush() }
                runCatching { audioTrack.stop() }
                runCatching { audioTrack.release() }
            }
        }
        synchronized(lock) {
            track = audioTrack
            val job = scope.launch(Dispatchers.IO) {
                val mixer = VaelithSoundscapeMixer(sampleRate = sampleRate)
                val framesPerBlock = 2048
                val stereoBuf = ShortArray(framesPerBlock * 2)
                val startElapsedMs = android.os.SystemClock.elapsedRealtime()
                try {
                    runCatching { audioTrack.play() }
                    while (isActive && _activeMixLayers.value.isNotEmpty()) {
                        var fade = 1.0f
                        if (sleepTotalSec != null) {
                            val elapsedSec = ((android.os.SystemClock.elapsedRealtime() - startElapsedMs) / 1000L).toInt()
                            val remSec = (sleepTotalSec - elapsedSec).coerceAtLeast(0)
                            _sleepRemainingSec.value = remSec
                            if (remSec <= 0) break
                            if (remSec <= 30) {
                                fade = (remSec / 30f).coerceIn(0f, 1f)
                            }
                        }
                        mixer.fillMixedStereoPcm16(
                            layers = _activeMixLayers.value,
                            out = stereoBuf,
                            frameCount = framesPerBlock,
                            masterVolume = masterVolume,
                            fadeMultiplier = fade,
                        )
                        val written = runCatching {
                            audioTrack.write(stereoBuf, 0, stereoBuf.size, AudioTrack.WRITE_BLOCKING)
                        }.getOrDefault(-1)
                        if (written < 0) break
                    }
                } finally {
                    releaseTrackOnce()
                    synchronized(lock) {
                        if (track === audioTrack) {
                            track = null
                            _sleepRemainingSec.value = null
                            _activePreset.value = AmbientSoundPreset.OFF
                            _activeMixLayers.value = emptyList()
                        }
                    }
                }
            }
            job.invokeOnCompletion { releaseTrackOnce() }
            playJob = job
        }
    }

    private fun startRealAudioLoop(
        scope: CoroutineScope,
        appCtx: Context,
        preset: AmbientSoundPreset,
        @RawRes resId: Int,
    ): Boolean {
        var createdMp: MediaPlayer? = null
        val player = runCatching {
            val mp = MediaPlayer()
            createdMp = mp
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            appCtx.resources.openRawResourceFd(resId).use { afd ->
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            mp.isLooping = true
            mp.prepare()
            mp.setVolume(0f, 0f)
            mp
        }.getOrElse {
            runCatching { createdMp?.release() }
            return false
        }

        synchronized(lock) {
            mediaPlayer = player
            playJob = scope.launch(Dispatchers.IO) {
                try {
                    runCatching { player.start() }
                    val targetVolume = 0.86f
                    val steps = 16
                    for (step in 1..steps) {
                        if (!isActive || _activePreset.value != preset) break
                        val fraction = step.toFloat() / steps.toFloat()
                        val v = targetVolume * fraction * fraction
                        runCatching { player.setVolume(v, v) }
                        delay(20L)
                    }
                } catch (_: Throwable) {
                    // Cancelled or released during rapid preset switching
                }
            }
        }
        return true
    }

    private fun startSynthesizerFallback(scope: CoroutineScope, preset: AmbientSoundPreset) {
        val sampleRate = VaelithAmbientSynthesizer.DEFAULT_SAMPLE_RATE
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(8192)
        val bufferBytes = (minBuf * 3).coerceAtLeast(16_384)

        val audioTrack = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build(),
                )
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: run {
            _activePreset.value = AmbientSoundPreset.OFF
            return
        }

        val released = java.util.concurrent.atomic.AtomicBoolean(false)
        fun releaseTrackOnce() {
            if (!released.compareAndSet(false, true)) return
            runCatching { audioTrack.pause() }
            runCatching { audioTrack.flush() }
            runCatching { audioTrack.stop() }
            runCatching { audioTrack.release() }
            synchronized(lock) {
                if (track === audioTrack) {
                    track = null
                }
            }
        }

        synchronized(lock) {
            track = audioTrack
            val job = scope.launch(Dispatchers.IO) {
                val synth = VaelithAmbientSynthesizer(
                    sampleRate = sampleRate,
                    seed = System.nanoTime(),
                )
                synth.reset(preset.kind)
                val framesPerBlock = 2048
                val stereoBuf = ShortArray(framesPerBlock * 2)
                try {
                    runCatching { audioTrack.play() }
                    while (isActive && _activePreset.value == preset) {
                        synth.fillStereoPcm16(
                            kind = preset.kind,
                            out = stereoBuf,
                            frameCount = framesPerBlock,
                            volume = 0.88f,
                        )
                        val written = runCatching {
                            audioTrack.write(stereoBuf, 0, stereoBuf.size, AudioTrack.WRITE_BLOCKING)
                        }.getOrDefault(-1)
                        if (written < 0) break
                    }
                } finally {
                    releaseTrackOnce()
                }
            }
            job.invokeOnCompletion { releaseTrackOnce() }
            playJob = job
        }
    }

    /** Smoothly updates per-track mix gains live without restarting the AudioTrack stream. */
    fun updateLayerVolumes(layers: List<SoundscapeLayer>) {
        if (_activeMixLayers.value.isEmpty() && _activePreset.value == AmbientSoundPreset.OFF) return
        val effective = layers
            .filter { it.kind != AmbientSoundKind.OFF && it.volume > 0.005f }
            .take(VaelithSoundscapeMixer.MAX_LAYERS)
        if (effective.isNotEmpty()) {
            _activeMixLayers.value = effective
            val singleVol = effective.first().volume.coerceIn(0f, 1f)
            synchronized(lock) {
                runCatching { mediaPlayer?.setVolume(singleVol, singleVol) }
            }
        }
    }

    fun stop() {
        _activePreset.value = AmbientSoundPreset.OFF
        _activeMixLayers.value = emptyList()
        _sleepRemainingSec.value = null
        val jobToCancel: Job?
        val playerToRelease: MediaPlayer?
        val trackToStop: AudioTrack?
        synchronized(lock) {
            jobToCancel = playJob
            playJob = null
            playerToRelease = mediaPlayer
            mediaPlayer = null
            trackToStop = track
            track = null
        }
        jobToCancel?.cancel()
        runCatching {
            if (playerToRelease?.isPlaying == true) {
                playerToRelease.pause()
            }
            playerToRelease?.stop()
            playerToRelease?.reset()
            playerToRelease?.release()
        }
        runCatching { trackToStop?.pause() }
        runCatching { trackToStop?.flush() }
        runCatching { trackToStop?.stop() }
    }
}
