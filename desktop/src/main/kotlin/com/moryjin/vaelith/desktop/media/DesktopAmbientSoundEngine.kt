package com.moryjin.vaelith.desktop.media

import com.moryjin.moriyumi.core.data.AmbientSoundKind
import com.moryjin.moriyumi.core.data.SoundscapeLayer
import com.moryjin.moriyumi.core.data.VaelithAmbientSynthesizer
import com.moryjin.moriyumi.core.data.VaelithSoundscapeMixer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

enum class DesktopAmbientPreset(
    val id: String,
    val labelAr: String,
    val kind: AmbientSoundKind,
) {
    OFF("OFF", "صامت", AmbientSoundKind.OFF),
    VINTAGE_AC("VINTAGE_AC", "مكيف قديم", AmbientSoundKind.VINTAGE_AC),
    RAIN("RAIN", "مطر ناعم", AmbientSoundKind.SOFT_RAIN),
    OCEAN_WAVES("OCEAN_WAVES", "أمواج البحر", AmbientSoundKind.OCEAN_WAVES),
    NIGHT_WIND("NIGHT_WIND", "رياح هادئة", AmbientSoundKind.NIGHT_WIND),
    THUNDERSTORM("THUNDERSTORM", "مطر ورعد بعيد", AmbientSoundKind.THUNDERSTORM),
    FIREPLACE("FIREPLACE", "موقد نار دافئ", AmbientSoundKind.FIREPLACE),
    NIGHT("NIGHT", "غابة ليلية", AmbientSoundKind.FOREST_NIGHT),
    CAFE("CAFE", "مقهى دافئ", AmbientSoundKind.COZY_CAFE),
    MEDITATION_DRONE("MEDITATION_DRONE", "أوتار تأمل هادئة", AmbientSoundKind.MEDITATION_DRONE),
    BROWN_NOISE("BROWN_NOISE", "ضوضاء بنية دافئة", AmbientSoundKind.BROWN_NOISE),
    CEILING_FAN("CEILING_FAN", "مروحة سقف", AmbientSoundKind.CEILING_FAN),
    NIGHT_TRAIN("NIGHT_TRAIN", "قطار ليلي", AmbientSoundKind.NIGHT_TRAIN),
    QUIET_TYPEWRITER("QUIET_TYPEWRITER", "آلة كاتبة هادئة", AmbientSoundKind.QUIET_TYPEWRITER),
}

/**
 * VÆLITH 1.2 «NEON» — 100% offline 3-track simultaneous focus soundscape mixer on Windows (`SourceDataLine`).
 * Powered by shared [VaelithSoundscapeMixer] (44.1 kHz 16-bit Stereo PCM, sleep fade-out timer, zero static).
 */
class DesktopAmbientSoundEngine : AutoCloseable {

    private val _activePreset = MutableStateFlow(DesktopAmbientPreset.OFF)
    val activePreset: StateFlow<DesktopAmbientPreset> = _activePreset.asStateFlow()

    private val _activeLayers = MutableStateFlow<List<SoundscapeLayer>>(emptyList())
    val activeLayers: StateFlow<List<SoundscapeLayer>> = _activeLayers.asStateFlow()

    private val _volume = MutableStateFlow(0.55f)
    val volume: StateFlow<Float> = _volume.asStateFlow()

    private val _sleepRemainingSec = MutableStateFlow<Int?>(null)
    val sleepRemainingSec: StateFlow<Int?> = _sleepRemainingSec.asStateFlow()

    private val closed = AtomicBoolean(false)
    private val running = AtomicBoolean(false)
    private var audioThread: Thread? = null
    private val lock = Any()

    @Volatile
    private var sleepDeadlineMs: Long = 0L

    private val liveMixer = VaelithSoundscapeMixer(sampleRate = SAMPLE_RATE)

    fun setPreset(preset: DesktopAmbientPreset, volume: Float = _volume.value) {
        if (closed.get()) return
        _volume.value = volume.coerceIn(0f, 1f)
        _activePreset.value = preset
        if (preset == DesktopAmbientPreset.OFF) {
            _activeLayers.value = emptyList()
            sleepDeadlineMs = 0L
            _sleepRemainingSec.value = null
            synchronized(lock) { stopThreadLocked() }
        } else {
            _activeLayers.value = listOf(SoundscapeLayer(preset.kind, 0.85f))
            synchronized(lock) {
                if (!running.get()) startThreadLocked()
            }
        }
    }

    /**
     * Toggles a track inside the 3-track simultaneous mixer (adds up to 3 layers, or removes if already active).
     */
    fun toggleLayer(preset: DesktopAmbientPreset, defaultLayerVolume: Float = 0.72f) {
        if (closed.get()) return
        if (preset == DesktopAmbientPreset.OFF) {
            stop()
            return
        }
        val current = _activeLayers.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.kind == preset.kind }
        if (existingIdx >= 0) {
            current.removeAt(existingIdx)
        } else {
            if (current.size >= VaelithSoundscapeMixer.MAX_LAYERS) {
                current.removeAt(0)
            }
            current.add(SoundscapeLayer(preset.kind, defaultLayerVolume.coerceIn(0.05f, 1f)))
        }
        applyLayers(current)
    }

    fun setLayerVolume(kind: AmbientSoundKind, layerVolume: Float) {
        if (closed.get()) return
        val updated = _activeLayers.value.map {
            if (it.kind == kind) it.copy(volume = layerVolume.coerceIn(0f, 1f)) else it
        }
        _activeLayers.value = updated
    }

    fun setSleepTimerMinutes(minutes: Int?) {
        if (minutes == null || minutes <= 0) {
            sleepDeadlineMs = 0L
            _sleepRemainingSec.value = null
        } else {
            sleepDeadlineMs = System.currentTimeMillis() + minutes * 60_000L
            _sleepRemainingSec.value = minutes * 60
        }
    }

    private fun applyLayers(layers: List<SoundscapeLayer>) {
        val clean = layers.filter { it.kind != AmbientSoundKind.OFF }.take(VaelithSoundscapeMixer.MAX_LAYERS)
        _activeLayers.value = clean
        if (clean.isEmpty()) {
            _activePreset.value = DesktopAmbientPreset.OFF
            sleepDeadlineMs = 0L
            _sleepRemainingSec.value = null
            synchronized(lock) { stopThreadLocked() }
        } else {
            _activePreset.value = DesktopAmbientPreset.entries.firstOrNull { it.kind == clean.first().kind }
                ?: DesktopAmbientPreset.VINTAGE_AC
            synchronized(lock) {
                if (!running.get()) startThreadLocked()
            }
        }
    }

    fun setVolume(volume: Float) {
        _volume.value = volume.coerceIn(0f, 1f)
    }

    fun stop() {
        _activePreset.value = DesktopAmbientPreset.OFF
        _activeLayers.value = emptyList()
        sleepDeadlineMs = 0L
        _sleepRemainingSec.value = null
        synchronized(lock) {
            stopThreadLocked()
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        stop()
    }

    /**
     * Pure deterministic procedural DSP generator for 16-bit mono PCM samples at 44.1 kHz.
     * Used by unit tests and offline audio inspection.
     */
    fun generatePcmBlock(
        preset: DesktopAmbientPreset,
        frameCount: Int,
        volume: Float,
        seed: Long = 42L,
    ): ShortArray {
        val clampedCount = frameCount.coerceAtLeast(0)
        val gain = volume.coerceIn(0f, 1f)
        if (preset == DesktopAmbientPreset.OFF || gain <= 0.0001f || clampedCount == 0) {
            return ShortArray(clampedCount)
        }
        val testSynth = VaelithAmbientSynthesizer(sampleRate = SAMPLE_RATE, seed = seed)
        testSynth.reset(preset.kind, seed = seed)
        val warmup = ShortArray(2048 * 2)
        testSynth.fillStereoPcm16(preset.kind, warmup, 2048, gain)
        return testSynth.generateMonoPcm16(preset.kind, clampedCount, gain)
    }

    @Volatile
    private var activeWorkerStopToken: AtomicBoolean? = null

    @Volatile
    private var activeLine: SourceDataLine? = null

    private fun startThreadLocked() {
        stopThreadLocked()
        val token = AtomicBoolean(true)
        activeWorkerStopToken = token
        running.set(true)
        val worker = Thread({
            val format = AudioFormat(SAMPLE_RATE.toFloat(), 16, 2, true, false)
            var line: SourceDataLine? = null
            try {
                line = AudioSystem.getSourceDataLine(format)
                activeLine = line
                line.open(format, BLOCK_FRAMES * 2 * 2 * 4)
                line.start()
                val workerMixer = VaelithSoundscapeMixer(sampleRate = SAMPLE_RATE)
                val stereoBuf = ShortArray(BLOCK_FRAMES * 2)
                val byteBuf = ByteArray(BLOCK_FRAMES * 4)
                val bb = ByteBuffer.wrap(byteBuf).order(ByteOrder.LITTLE_ENDIAN)
                while (token.get() && !closed.get()) {
                    val layers = _activeLayers.value
                    if (layers.isEmpty()) break
                    var fade = 1.0f
                    val deadline = sleepDeadlineMs
                    if (deadline > 0L) {
                        val remMs = (deadline - System.currentTimeMillis()).coerceAtLeast(0L)
                        val remSec = (remMs / 1000L).toInt()
                        _sleepRemainingSec.value = remSec
                        if (remMs <= 0L) {
                            _activePreset.value = DesktopAmbientPreset.OFF
                            _activeLayers.value = emptyList()
                            sleepDeadlineMs = 0L
                            _sleepRemainingSec.value = null
                            break
                        }
                        if (remMs <= 30_000L) {
                            fade = (remMs.toFloat() / 30_000f).coerceIn(0f, 1f)
                        }
                    }
                    workerMixer.fillMixedStereoPcm16(
                        layers = layers,
                        out = stereoBuf,
                        frameCount = BLOCK_FRAMES,
                        masterVolume = _volume.value,
                        fadeMultiplier = fade,
                    )
                    bb.clear()
                    for (s in stereoBuf) bb.putShort(s)
                    line.write(byteBuf, 0, byteBuf.size)
                }
            } catch (_: Throwable) {
                // Headless or no audio device available — degrade cleanly without crashing app
            } finally {
                if (activeLine === line) activeLine = null
                runCatching { line?.stop() }
                runCatching { line?.flush() }
                runCatching { line?.close() }
                if (activeWorkerStopToken === token) {
                    running.set(false)
                }
            }
        }, "Vaelith-AmbientAudio").apply {
            isDaemon = true
            start()
        }
        audioThread = worker
    }

    private fun stopThreadLocked() {
        activeWorkerStopToken?.set(false)
        activeWorkerStopToken = null
        running.set(false)
        val lineToStop = activeLine
        activeLine = null
        runCatching { lineToStop?.stop() }
        runCatching { lineToStop?.flush() }
        runCatching { lineToStop?.close() }
        val t = audioThread
        audioThread = null
        if (t != null && t !== Thread.currentThread()) {
            t.interrupt()
            runCatching { t.join(400L) }
        }
    }

    companion object {
        const val SAMPLE_RATE = VaelithAmbientSynthesizer.DEFAULT_SAMPLE_RATE
        private const val BLOCK_FRAMES = 2048
    }
}
