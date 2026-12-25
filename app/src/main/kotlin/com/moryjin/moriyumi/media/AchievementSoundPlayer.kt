package com.moryjin.moriyumi.media

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.SystemClock
import com.moryjin.moriyumi.core.model.StickerRarity
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Pure Offline Polyphonic Achievement Chime Synthesizer for VÆLITH 1.2 «NEON».
 * Zero external audio assets, zero network calls, API 24+ safe.
 * Synthesizes warm harmonic bell arpeggios tailored to achievement rarity,
 * while strictly respecting Silent/Vibrate/DND/system-mute modes, transient AudioFocus ducking,
 * single-slot coalescing (zero queue pile-up), and release lifecycle safety.
 */
class AchievementSoundPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "vaelith-achievement-chime").apply { isDaemon = true }
    }
    private val lastPlayedElapsedMs = AtomicLong(-MIN_INTERVAL_MS)
    private val released = AtomicBoolean(false)
    private val isPlaying = AtomicBoolean(false)

    fun playForRarity(rarity: StickerRarity) {
        val notes = when (rarity) {
            StickerRarity.COMMON -> listOf(
                ChimeNote(523.25, 0.00, 0.34, 0.32),   // C5
                ChimeNote(783.99, 0.11, 0.42, 0.36),   // G5
            )
            StickerRarity.RARE -> listOf(
                ChimeNote(587.33, 0.00, 0.34, 0.32),   // D5
                ChimeNote(739.99, 0.10, 0.36, 0.34),   // F#5
                ChimeNote(880.00, 0.20, 0.48, 0.38),   // A5
            )
            StickerRarity.EPIC -> listOf(
                ChimeNote(523.25, 0.00, 0.36, 0.30),   // C5
                ChimeNote(659.25, 0.09, 0.38, 0.32),   // E5
                ChimeNote(783.99, 0.18, 0.42, 0.35),   // G5
                ChimeNote(1174.66, 0.27, 0.56, 0.38),  // D6
            )
            StickerRarity.LEGENDARY -> listOf(
                ChimeNote(523.25, 0.00, 0.42, 0.30),   // C5
                ChimeNote(659.25, 0.08, 0.44, 0.32),   // E5
                ChimeNote(783.99, 0.16, 0.48, 0.34),   // G5
                ChimeNote(987.77, 0.24, 0.54, 0.36),   // B5
                ChimeNote(1046.50, 0.33, 0.68, 0.40),  // C6
            )
            StickerRarity.MYTHIC -> listOf(
                ChimeNote(523.25, 0.00, 0.48, 0.30),   // C5
                ChimeNote(659.25, 0.07, 0.50, 0.32),   // E5
                ChimeNote(783.99, 0.14, 0.54, 0.34),   // G5
                ChimeNote(987.77, 0.21, 0.58, 0.34),   // B5
                ChimeNote(1046.50, 0.29, 0.72, 0.38),  // C6
                ChimeNote(1567.98, 0.39, 0.80, 0.34),  // G6 shimmer
            )
        }
        playSequence(notes)
    }

    fun playDailyGoalFanfare() {
        playSequence(
            listOf(
                ChimeNote(523.25, 0.00, 0.38, 0.32),   // C5
                ChimeNote(659.25, 0.09, 0.40, 0.34),   // E5
                ChimeNote(783.99, 0.18, 0.44, 0.36),   // G5
                ChimeNote(1046.50, 0.28, 0.65, 0.40),  // C6
            ),
        )
    }

    private fun shouldSuppressAudio(audioManager: AudioManager?): Boolean {
        if (audioManager != null) {
            if (audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) return true
            val sysVol = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_SYSTEM) }.getOrDefault(1)
            val musicVol = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(1)
            if (sysVol <= 0 && musicVol <= 0) return true
        }
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (nm != null) {
            val filter = runCatching { nm.currentInterruptionFilter }.getOrDefault(NotificationManager.INTERRUPTION_FILTER_ALL)
            if (filter == NotificationManager.INTERRUPTION_FILTER_NONE ||
                filter == NotificationManager.INTERRUPTION_FILTER_ALARMS
            ) {
                return true
            }
        }
        return false
    }

    private fun playSequence(notes: List<ChimeNote>) {
        if (notes.isEmpty() || released.get()) return
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (shouldSuppressAudio(audioManager)) return
        if (!isPlaying.compareAndSet(false, true)) return

        val now = SystemClock.elapsedRealtime()
        val prev = lastPlayedElapsedMs.get()
        if (now - prev < MIN_INTERVAL_MS || !lastPlayedElapsedMs.compareAndSet(prev, now)) {
            isPlaying.set(false)
            return
        }

        val submitted = runCatching {
            executor.execute {
                try {
                    if (released.get()) return@execute
                    runCatching {
                        val pcm = synthesizePcm16(notes)
                        playPcmBlocking(pcm, audioManager)
                    }
                } finally {
                    isPlaying.set(false)
                }
            }
        }
        if (submitted.isFailure) {
            isPlaying.set(false)
        }
    }

    private fun playPcmBlocking(pcm: ShortArray, audioManager: AudioManager?) {
        if (pcm.isEmpty() || released.get()) return
        val byteLen = pcm.size * 2
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(2048)
        val bufferBytes = maxOf(byteLen, minBuf)

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val track = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        } else {
            @Suppress("DEPRECATION")
            AudioTrack(
                attrs,
                format,
                bufferBytes,
                AudioTrack.MODE_STATIC,
                AudioManager.AUDIO_SESSION_ID_GENERATE,
            )
        }
        var focusRequest: AudioFocusRequest? = null
        var focusAcquired = false
        try {
            if (track.state != AudioTrack.STATE_INITIALIZED) return
            if (audioManager != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(attrs)
                        .build()
                    focusRequest = req
                    focusAcquired = runCatching { audioManager.requestAudioFocus(req) }.isSuccess
                } else {
                    @Suppress("DEPRECATION")
                    focusAcquired = runCatching {
                        audioManager.requestAudioFocus(
                            null,
                            AudioManager.STREAM_SYSTEM,
                            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
                        )
                    }.isSuccess
                }
            }
            val written = track.write(pcm, 0, pcm.size)
            if (written <= 0) return
            track.play()
            val durationMs = ((pcm.size.toLong() * 1000L) / SAMPLE_RATE) + 80L
            Thread.sleep(durationMs.coerceAtMost(2_000L))
        } finally {
            runCatching {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop()
            }
            runCatching { track.release() }
            if (audioManager != null && focusAcquired) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    focusRequest?.let { req -> runCatching { audioManager.abandonAudioFocusRequest(req) } }
                } else {
                    @Suppress("DEPRECATION")
                    runCatching { audioManager.abandonAudioFocus(null) }
                }
            }
        }
    }

    fun release() {
        released.set(true)
        isPlaying.set(false)
        runCatching { executor.shutdownNow() }
    }

    internal data class ChimeNote(
        val freqHz: Double,
        val startSec: Double,
        val durationSec: Double,
        val amplitude: Double,
    )

    companion object {
        private const val SAMPLE_RATE = 44_100
        private const val MIN_INTERVAL_MS = 600L

        internal fun synthesizePcm16(notes: List<ChimeNote>): ShortArray {
            val totalSec = (notes.maxOfOrNull { it.startSec + it.durationSec } ?: 0.5).coerceIn(0.1, 1.8)
            val totalSamples = (totalSec * SAMPLE_RATE).toInt()
            val mix = DoubleArray(totalSamples)

            for (n in notes) {
                val startIdx = (n.startSec * SAMPLE_RATE).toInt().coerceIn(0, totalSamples - 1)
                val durSamples = (n.durationSec * SAMPLE_RATE).toInt().coerceAtLeast(1)
                val endIdx = (startIdx + durSamples).coerceAtMost(totalSamples)
                val attackSamples = (0.008 * SAMPLE_RATE).toInt().coerceAtLeast(1)
                val twoPi = 2.0 * PI

                for (i in startIdx until endIdx) {
                    val local = i - startIdx
                    val t = local.toDouble() / SAMPLE_RATE
                    val envAttack = if (local < attackSamples) local.toDouble() / attackSamples else 1.0
                    val envDecay = exp(-t * (6.2 / n.durationSec.coerceAtLeast(0.2)))
                    // Warm crystalline bell overtones (fundamental + 2nd + soft 3rd harmonic)
                    val wave = 0.72 * sin(twoPi * n.freqHz * t) +
                        0.20 * sin(twoPi * (n.freqHz * 2.0) * t) * exp(-t * 4.0) +
                        0.08 * sin(twoPi * (n.freqHz * 3.0) * t) * exp(-t * 8.0)
                    mix[i] += wave * n.amplitude * envAttack * envDecay
                }
            }

            // Soft limiter + smooth fade-out tail so zero click occurs at buffer end
            val out = ShortArray(totalSamples)
            val tailFade = (0.015 * SAMPLE_RATE).toInt().coerceAtLeast(1)
            for (i in 0 until totalSamples) {
                var v = mix[i]
                if (i >= totalSamples - tailFade) {
                    v *= (totalSamples - i).toDouble() / tailFade
                }
                val clamped = v.coerceIn(-0.92, 0.92)
                out[i] = (clamped * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }
    }
}
