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
 * Synthesizes warm harmonic bell arpeggios tailored to achievement rarity and streams
 * interleaved stereo 44.1 kHz PCM via [AudioTrack.MODE_STREAM] on [AudioAttributes.USAGE_MEDIA]
 * so chimes are reliably audible on Media volume across all Android OEM HALs (even on Vibrate
 * mode when Media volume is enabled), while respecting Media mute, Total Silence DND (for
 * automatic chimes), transient AudioFocus ducking, single-slot coalescing, and release safety.
 */
class AchievementSoundPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "vaelith-achievement-chime").apply { isDaemon = true }
    }
    private val lastPlayedElapsedMs = AtomicLong(-MIN_INTERVAL_MS)
    private val released = AtomicBoolean(false)
    private val isPlaying = AtomicBoolean(false)

    fun playForRarity(rarity: StickerRarity, isUserPreview: Boolean = false) {
        val notes = when (rarity) {
            StickerRarity.COMMON -> listOf(
                ChimeNote(523.25, 0.00, 0.34, 0.58),   // C5
                ChimeNote(783.99, 0.11, 0.42, 0.64),   // G5
            )
            StickerRarity.RARE -> listOf(
                ChimeNote(587.33, 0.00, 0.34, 0.58),   // D5
                ChimeNote(739.99, 0.10, 0.36, 0.62),   // F#5
                ChimeNote(880.00, 0.20, 0.48, 0.68),   // A5
            )
            StickerRarity.EPIC -> listOf(
                ChimeNote(523.25, 0.00, 0.36, 0.56),   // C5
                ChimeNote(659.25, 0.09, 0.38, 0.60),   // E5
                ChimeNote(783.99, 0.18, 0.42, 0.64),   // G5
                ChimeNote(1174.66, 0.27, 0.56, 0.70),  // D6
            )
            StickerRarity.LEGENDARY -> listOf(
                ChimeNote(523.25, 0.00, 0.42, 0.56),   // C5
                ChimeNote(659.25, 0.08, 0.44, 0.60),   // E5
                ChimeNote(783.99, 0.16, 0.48, 0.64),   // G5
                ChimeNote(987.77, 0.24, 0.54, 0.68),   // B5
                ChimeNote(1046.50, 0.33, 0.68, 0.72),  // C6
            )
            StickerRarity.MYTHIC -> listOf(
                ChimeNote(523.25, 0.00, 0.48, 0.56),   // C5
                ChimeNote(659.25, 0.07, 0.50, 0.60),   // E5
                ChimeNote(783.99, 0.14, 0.54, 0.64),   // G5
                ChimeNote(987.77, 0.21, 0.58, 0.66),   // B5
                ChimeNote(1046.50, 0.29, 0.72, 0.72),  // C6
                ChimeNote(1567.98, 0.39, 0.80, 0.62),  // G6 shimmer
            )
        }
        playSequence(notes, isUserPreview = isUserPreview)
    }

    fun playDailyGoalFanfare() {
        playSequence(
            listOf(
                ChimeNote(523.25, 0.00, 0.38, 0.58),   // C5
                ChimeNote(659.25, 0.09, 0.40, 0.62),   // E5
                ChimeNote(783.99, 0.18, 0.44, 0.66),   // G5
                ChimeNote(1046.50, 0.28, 0.65, 0.72),  // C6
            ),
            isUserPreview = false,
        )
    }

    private fun shouldSuppressAudio(audioManager: AudioManager?, isUserPreview: Boolean): Boolean {
        // Explicit user preview taps (e.g. "🔊 نغمة الإنجاز") always attempt playback on Media stream
        // so Vibrate mode, DND, or OEM stream-reporting quirks never silently swallow a manual test tap.
        if (isUserPreview) return false
        if (audioManager != null) {
            val musicVol = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(1)
            if (musicVol <= 0) return true
        }
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (nm != null) {
            val filter = runCatching { nm.currentInterruptionFilter }.getOrDefault(NotificationManager.INTERRUPTION_FILTER_ALL)
            if (filter == NotificationManager.INTERRUPTION_FILTER_NONE) {
                return true
            }
        }
        return false
    }

    private fun playSequence(notes: List<ChimeNote>, isUserPreview: Boolean) {
        if (notes.isEmpty() || released.get()) return
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (shouldSuppressAudio(audioManager, isUserPreview)) return
        if (!isPlaying.compareAndSet(false, true)) return

        val minInterval = if (isUserPreview) PREVIEW_MIN_INTERVAL_MS else MIN_INTERVAL_MS
        val now = SystemClock.elapsedRealtime()
        val prev = lastPlayedElapsedMs.get()
        if (now - prev < minInterval || !lastPlayedElapsedMs.compareAndSet(prev, now)) {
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
        val stereo = toStereoWithTailSilence(pcm, TRAILING_SILENCE_FRAMES)
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(8_192)
        val bufferBytes = maxOf(minBuf * 2, 16_384)

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build()

        val track = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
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
                            AudioManager.STREAM_MUSIC,
                            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
                        )
                    }.isSuccess
                }
            }
            track.play()
            var offset = 0
            while (offset < stereo.size && !released.get()) {
                val chunk = minOf(STREAM_CHUNK_SHORTS, stereo.size - offset)
                val written = track.write(stereo, offset, chunk, AudioTrack.WRITE_BLOCKING)
                if (written <= 0) break
                offset += written
            }
            // Allow hardware AudioTrack ring buffer to finish draining the bell decay cleanly.
            val drainDeadline = SystemClock.elapsedRealtime() + 360L
            while (!released.get() && SystemClock.elapsedRealtime() < drainDeadline) {
                val head = runCatching { track.playbackHeadPosition }.getOrDefault(pcm.size)
                if (head >= pcm.size) break
                Thread.sleep(15L)
            }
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
        private const val PREVIEW_MIN_INTERVAL_MS = 220L
        private const val STREAM_CHUNK_SHORTS = 4_096
        private const val TRAILING_SILENCE_FRAMES = (SAMPLE_RATE * 0.18).toInt()

        internal fun toStereoWithTailSilence(mono: ShortArray, trailingSilenceFrames: Int): ShortArray {
            val safeTail = trailingSilenceFrames.coerceAtLeast(0)
            val stereo = ShortArray((mono.size + safeTail) * 2)
            for (i in mono.indices) {
                val s = mono[i]
                stereo[i * 2] = s
                stereo[i * 2 + 1] = s
            }
            return stereo
        }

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
                    val envDecay = exp(-t * (5.6 / n.durationSec.coerceAtLeast(0.2)))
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
                val clamped = v.coerceIn(-0.94, 0.94)
                out[i] = (clamped * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }
    }
}
