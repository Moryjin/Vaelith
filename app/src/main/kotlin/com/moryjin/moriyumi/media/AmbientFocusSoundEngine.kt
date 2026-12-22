package com.moryjin.moriyumi.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.SystemClock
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
    VINTAGE_AC("مكيف قديم", "❄️", AmbientSoundKind.VINTAGE_AC, R.raw.ambient_vintage_ac),
    SOFT_RAIN("مطر ناعم", "🌧️", AmbientSoundKind.SOFT_RAIN, R.raw.ambient_soft_rain),
    OCEAN_WAVES("أمواج البحر", "🌊", AmbientSoundKind.OCEAN_WAVES, R.raw.ambient_ocean_waves),
    NIGHT_WIND("رياح هادئة", "🍃", AmbientSoundKind.NIGHT_WIND, R.raw.ambient_night_wind),
    THUNDERSTORM("مطر ورعد بعيد", "⛈️", AmbientSoundKind.THUNDERSTORM, R.raw.ambient_thunderstorm),
    FIREPLACE("موقد نار دافئ", "🔥", AmbientSoundKind.FIREPLACE, R.raw.ambient_fireplace),
    FOREST_NIGHT("غابة ليلية", "🌲", AmbientSoundKind.FOREST_NIGHT, R.raw.ambient_forest_night),
    COZY_CAFE("مقهى دافئ", "☕", AmbientSoundKind.COZY_CAFE, R.raw.ambient_cozy_cafe),
    MEDITATION_DRONE("أوتار تأمل هادئة", "🎵", AmbientSoundKind.MEDITATION_DRONE, R.raw.ambient_meditation_drone),
    BROWN_NOISE("ضوضاء بنية دافئة", "🟤", AmbientSoundKind.BROWN_NOISE, R.raw.ambient_brown_noise),
    CEILING_FAN("مروحة سقف", "🌀", AmbientSoundKind.CEILING_FAN, R.raw.ambient_ceiling_fan),
    NIGHT_TRAIN("قطار ليلي", "🚆", AmbientSoundKind.NIGHT_TRAIN, R.raw.ambient_night_train),
    QUIET_TYPEWRITER("آلة كاتبة هادئة", "⌨️", AmbientSoundKind.QUIET_TYPEWRITER, R.raw.ambient_quiet_typewriter),
}

/**
 * 100% Offline Studio Focus Sound Engine (VÆLITH 1.2 «NEON»).
 *
 * Primary path: plays and mixes up to 3 simultaneous real, seamlessly crossfaded,
 * loudness-normalized (-18 LUFS / -1.5 dBTP) open-licensed OGG Vorbis studio recordings
 * bundled in `res/raw/` via hardware-decoded [MediaPlayer] channels with smooth fade-ins,
 * live per-layer volume sliders, zero-stutter layer diffing, and an optional sleep fade-out timer.
 *
 * Automatic fallback: streams warm stereo PCM via [VaelithSoundscapeMixer] & [AudioTrack]
 * only if invoked without a Context (e.g., headless tests) or if platform media playback fails.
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
    private val activePlayers = LinkedHashMap<AmbientSoundKind, MediaPlayer>()
    private val fadeJobs = HashMap<AmbientSoundKind, Job>()
    private var sleepTimerJob: Job? = null
    private var synthFallbackJob: Job? = null
    private var synthTrack: AudioTrack? = null
    @Volatile
    private var currentMasterVolume: Float = 0.86f
    @Volatile
    private var currentSleepFadeMultiplier: Float = 1.0f
    private var mixGeneration: Long = 0L

    fun selectPreset(scope: CoroutineScope, preset: AmbientSoundPreset) {
        if (preset == AmbientSoundPreset.OFF) {
            stop()
            return
        }
        setMixLayers(
            scope = scope,
            layers = listOf(SoundscapeLayer(preset.kind, 0.85f)),
            masterVolume = 0.86f,
            sleepTimerMinutes = null,
        )
    }

    /**
     * Starts or smoothly updates up to 3 simultaneous real offline soundscape recordings
     * with per-layer gains and an optional sleep fade-out timer.
     */
    fun setMixLayers(
        scope: CoroutineScope,
        layers: List<SoundscapeLayer>,
        masterVolume: Float = 0.86f,
        sleepTimerMinutes: Int? = null,
    ) {
        val effective = layers
            .filter { it.kind != AmbientSoundKind.OFF && it.volume > 0.01f }
            .distinctBy { it.kind }
            .take(VaelithSoundscapeMixer.MAX_LAYERS)

        if (effective.isEmpty()) {
            stop()
            return
        }

        val appCtx = context?.applicationContext
        if (appCtx != null && effective.all { presetForKind(it.kind)?.rawResId != null }) {
            // Prepare & release MediaPlayers on Dispatchers.IO so tapping soundscapes never janks the Main thread
            scope.launch(Dispatchers.IO) {
                val ok = applyRealMediaPlayerMix(scope, appCtx, effective, masterVolume, sleepTimerMinutes)
                if (!ok) {
                    startSynthesizerFallbackMix(scope, effective, masterVolume, sleepTimerMinutes)
                }
            }
            return
        }

        // Fallback to procedural synthesizer only if no Context or MediaPlayer unavailable
        startSynthesizerFallbackMix(scope, effective, masterVolume, sleepTimerMinutes)
    }

    private fun applyRealMediaPlayerMix(
        scope: CoroutineScope,
        appCtx: Context,
        effective: List<SoundscapeLayer>,
        masterVolume: Float,
        sleepTimerMinutes: Int?,
    ): Boolean {
        stopSynthFallbackOnly()

        val desiredKinds = effective.map { it.kind }.toSet()
        val playersToRelease = ArrayList<MediaPlayer>()
        val newlyCreated = ArrayList<Pair<SoundscapeLayer, MediaPlayer>>()
        val existingToRetune = ArrayList<Pair<SoundscapeLayer, MediaPlayer>>()
        val headroom = layerMixHeadroom(effective.size)
        val clampedMaster = masterVolume.coerceIn(0f, 1f)
        val callGeneration: Long

        synchronized(lock) {
            mixGeneration += 1L
            callGeneration = mixGeneration
            currentMasterVolume = clampedMaster
            if (sleepTimerMinutes == null) {
                currentSleepFadeMultiplier = 1.0f
            }

            // 1. Remove and schedule release for layers no longer active (keeps continuing layers stutter-free!)
            val iter = activePlayers.entries.iterator()
            while (iter.hasNext()) {
                val (kind, mp) = iter.next()
                if (kind !in desiredKinds) {
                    fadeJobs.remove(kind)?.cancel()
                    playersToRelease.add(mp)
                    iter.remove()
                }
            }
        }

        playersToRelease.forEach { releaseMediaPlayerSafely(it) }

        // 2. Prepare MediaPlayers for newly added layers outside the lock
        for (layer in effective) {
            val existing = synchronized(lock) { activePlayers[layer.kind] }
            if (existing != null) {
                existingToRetune.add(layer to existing)
                continue
            }
            val resId = presetForKind(layer.kind)?.rawResId ?: return false
            val prepared = createLoopingMediaPlayer(appCtx, resId)
            if (prepared == null) {
                newlyCreated.forEach { (_, mp) -> releaseMediaPlayerSafely(mp) }
                return false
            }
            newlyCreated.add(layer to prepared)
        }

        // 3. Commit active layers (discarding if a newer setMixLayers/stop call superseded us while preparing!)
        val supersededPlayers = ArrayList<MediaPlayer>()
        var committed = false
        synchronized(lock) {
            if (mixGeneration != callGeneration) {
                newlyCreated.forEach { (_, mp) -> supersededPlayers.add(mp) }
            } else {
                committed = true
                // Publish StateFlows BEFORE launching fade-in coroutines so step 1 never sees stale empty layers
                _activeMixLayers.value = effective
                _activePreset.value = presetForKind(effective.first().kind) ?: AmbientSoundPreset.SOFT_RAIN

                for ((layer, mp) in newlyCreated) {
                    val replaced = activePlayers.put(layer.kind, mp)
                    if (replaced != null && replaced !== mp) {
                        supersededPlayers.add(replaced)
                    }
                }
                val fadeMult = currentSleepFadeMultiplier
                for ((layer, mp) in existingToRetune) {
                    val vol = computeChannelGain(layer.volume, clampedMaster, headroom, fadeMult)
                    runCatching { mp.setVolume(vol, vol) }
                }
                for ((layer, mp) in newlyCreated) {
                    fadeJobs.remove(layer.kind)?.cancel()
                    fadeJobs[layer.kind] = scope.launch(Dispatchers.IO) {
                        try {
                            runCatching { mp.start() }
                            val steps = 14
                            for (step in 1..steps) {
                                if (!isActive) break
                                val curLayers = _activeMixLayers.value
                                val curLayer = curLayers.firstOrNull { it.kind == layer.kind } ?: break
                                val target = computeChannelGain(
                                    layerVolume = curLayer.volume,
                                    masterVolume = currentMasterVolume,
                                    mixHeadroom = layerMixHeadroom(curLayers.size),
                                    fadeMultiplier = currentSleepFadeMultiplier,
                                )
                                val frac = step.toFloat() / steps.toFloat()
                                val eased = target * frac * frac
                                runCatching { mp.setVolume(eased, eased) }
                                delay(20L)
                            }
                        } catch (_: Throwable) {
                            // Released during rapid preset toggle
                        }
                    }
                }
            }
        }
        supersededPlayers.forEach { releaseMediaPlayerSafely(it) }
        if (!committed) return true

        // 4. Configure or clear sleep fade-out timer
        configureSleepTimer(scope, sleepTimerMinutes)
        return true
    }

    private fun configureSleepTimer(scope: CoroutineScope, sleepTimerMinutes: Int?) {
        val oldTimer: Job?
        synchronized(lock) {
            oldTimer = sleepTimerJob
            sleepTimerJob = null
            currentSleepFadeMultiplier = 1.0f
        }
        oldTimer?.cancel()

        val totalSec = sleepTimerMinutes?.takeIf { it > 0 }?.times(60)
        _sleepRemainingSec.value = totalSec
        if (totalSec == null) {
            applyCurrentVolumesToActivePlayers()
            return
        }

        val startElapsedMs = SystemClock.elapsedRealtime()
        val job = scope.launch(Dispatchers.IO) {
            while (isActive && _activeMixLayers.value.isNotEmpty()) {
                val elapsedSec = ((SystemClock.elapsedRealtime() - startElapsedMs) / 1000L).toInt()
                val remSec = (totalSec - elapsedSec).coerceAtLeast(0)
                _sleepRemainingSec.value = remSec
                if (remSec <= 0) {
                    stop()
                    break
                }
                val fade = if (remSec <= 30) (remSec / 30f).coerceIn(0f, 1f) else 1.0f
                synchronized(lock) { currentSleepFadeMultiplier = fade }
                if (remSec <= 30) {
                    applyCurrentVolumesToActivePlayers()
                }
                delay(1_000L)
            }
        }
        synchronized(lock) { sleepTimerJob = job }
    }

    private fun createLoopingMediaPlayer(appCtx: Context, @RawRes resId: Int): MediaPlayer? {
        var created: MediaPlayer? = null
        return runCatching {
            val mp = MediaPlayer()
            created = mp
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
            releaseMediaPlayerSafely(created)
            null
        }
    }

    private fun startSynthesizerFallbackMix(
        scope: CoroutineScope,
        effective: List<SoundscapeLayer>,
        masterVolume: Float,
        sleepTimerMinutes: Int?,
    ) {
        stop()
        _activeMixLayers.value = effective
        _activePreset.value = presetForKind(effective.first().kind) ?: AmbientSoundPreset.SOFT_RAIN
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
            synthTrack = audioTrack
            val job = scope.launch(Dispatchers.IO) {
                val mixer = VaelithSoundscapeMixer(sampleRate = sampleRate)
                val framesPerBlock = 2048
                val stereoBuf = ShortArray(framesPerBlock * 2)
                val startElapsedMs = SystemClock.elapsedRealtime()
                try {
                    runCatching { audioTrack.play() }
                    while (isActive && _activeMixLayers.value.isNotEmpty()) {
                        var fade = 1.0f
                        if (sleepTotalSec != null) {
                            val elapsedSec = ((SystemClock.elapsedRealtime() - startElapsedMs) / 1000L).toInt()
                            val remSec = (sleepTotalSec - elapsedSec).coerceAtLeast(0)
                            _sleepRemainingSec.value = remSec
                            if (remSec <= 0) break
                            if (remSec <= 30) fade = (remSec / 30f).coerceIn(0f, 1f)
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
                        if (synthTrack === audioTrack) {
                            synthTrack = null
                            _sleepRemainingSec.value = null
                            _activePreset.value = AmbientSoundPreset.OFF
                            _activeMixLayers.value = emptyList()
                        }
                    }
                }
            }
            job.invokeOnCompletion { releaseTrackOnce() }
            synthFallbackJob = job
        }
    }

    /** Smoothly updates per-track mix gains live across all active MediaPlayer layers without restarting playback. */
    fun updateLayerVolumes(layers: List<SoundscapeLayer>) {
        if (_activeMixLayers.value.isEmpty() && _activePreset.value == AmbientSoundPreset.OFF) return
        val effective = layers
            .filter { it.kind != AmbientSoundKind.OFF && it.volume > 0.005f }
            .distinctBy { it.kind }
            .take(VaelithSoundscapeMixer.MAX_LAYERS)
        if (effective.isEmpty()) {
            stop()
            return
        }
        _activeMixLayers.value = effective
        applyCurrentVolumesToActivePlayers()
    }

    private fun applyCurrentVolumesToActivePlayers() {
        val currentLayers = _activeMixLayers.value
        val byKind = currentLayers.associateBy { it.kind }
        val headroom = layerMixHeadroom(currentLayers.size)
        synchronized(lock) {
            val master = currentMasterVolume
            val fade = currentSleepFadeMultiplier
            for ((kind, mp) in activePlayers) {
                val layer = byKind[kind]
                val vol = if (layer != null) {
                    computeChannelGain(layer.volume, master, headroom, fade)
                } else {
                    0f
                }
                runCatching { mp.setVolume(vol, vol) }
            }
        }
    }

    private fun stopSynthFallbackOnly() {
        val jobToCancel: Job?
        val trackToStop: AudioTrack?
        synchronized(lock) {
            jobToCancel = synthFallbackJob
            synthFallbackJob = null
            trackToStop = synthTrack
            synthTrack = null
        }
        jobToCancel?.cancel()
        runCatching { trackToStop?.pause() }
        runCatching { trackToStop?.flush() }
        runCatching { trackToStop?.stop() }
    }

    private fun releaseMediaPlayerSafely(mp: MediaPlayer?) {
        if (mp == null) return
        runCatching { if (mp.isPlaying) mp.pause() }
        runCatching { mp.stop() }
        runCatching { mp.reset() }
        runCatching { mp.release() }
    }

    fun stop() {
        _activePreset.value = AmbientSoundPreset.OFF
        _activeMixLayers.value = emptyList()
        _sleepRemainingSec.value = null

        val playersToRelease: List<MediaPlayer>
        val jobsToCancel: List<Job>
        val timerToCancel: Job?
        val synthJobToCancel: Job?
        val trackToStop: AudioTrack?
        synchronized(lock) {
            mixGeneration += 1L
            playersToRelease = activePlayers.values.toList()
            activePlayers.clear()
            jobsToCancel = fadeJobs.values.toList()
            fadeJobs.clear()
            timerToCancel = sleepTimerJob
            sleepTimerJob = null
            synthJobToCancel = synthFallbackJob
            synthFallbackJob = null
            trackToStop = synthTrack
            synthTrack = null
            currentSleepFadeMultiplier = 1.0f
        }
        timerToCancel?.cancel()
        jobsToCancel.forEach { it.cancel() }
        synthJobToCancel?.cancel()
        playersToRelease.forEach { releaseMediaPlayerSafely(it) }
        runCatching { trackToStop?.pause() }
        runCatching { trackToStop?.flush() }
        runCatching { trackToStop?.stop() }
    }

    companion object {
        fun presetForKind(kind: AmbientSoundKind): AmbientSoundPreset? =
            AmbientSoundPreset.entries.firstOrNull { it.kind == kind }

        fun layerMixHeadroom(activeLayerCount: Int): Float = when {
            activeLayerCount <= 1 -> 1.0f
            activeLayerCount == 2 -> 0.84f
            else -> 0.72f
        }

        fun computeChannelGain(
            layerVolume: Float,
            masterVolume: Float,
            mixHeadroom: Float,
            fadeMultiplier: Float,
        ): Float = (layerVolume.coerceIn(0f, 1f) * masterVolume.coerceIn(0f, 1f) * mixHeadroom * fadeMultiplier.coerceIn(0f, 1f))
            .coerceIn(0f, 1f)
    }
}
