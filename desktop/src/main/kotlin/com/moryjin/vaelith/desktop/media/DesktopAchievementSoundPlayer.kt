package com.moryjin.vaelith.desktop.media

import com.moryjin.moriyumi.core.model.StickerRarity
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Pure-JVM Offline Polyphonic Achievement Chime Synthesizer for VÆLITH Desktop 1.2 «NEON».
 * Parity with Android `AchievementSoundPlayer`: warm harmonic bell arpeggios per rarity,
 * zero external audio assets, single-slot coalescing, and clean shutdown on close.
 */
class DesktopAchievementSoundPlayer : AutoCloseable {
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "vaelith-desktop-achievement-chime").apply { isDaemon = true }
    }
    private val released = AtomicBoolean(false)
    private val isPlaying = AtomicBoolean(false)
    private val lastPlayedNanos = AtomicLong(System.nanoTime() - MIN_INTERVAL_NS)

    fun playForRarity(rarity: StickerRarity) {
        val notes = when (rarity) {
            StickerRarity.COMMON -> listOf(
                ChimeNote(523.25, 0.00, 0.34, 0.28),
                ChimeNote(783.99, 0.11, 0.42, 0.32),
            )
            StickerRarity.RARE -> listOf(
                ChimeNote(587.33, 0.00, 0.34, 0.28),
                ChimeNote(739.99, 0.10, 0.36, 0.30),
                ChimeNote(880.00, 0.20, 0.48, 0.34),
            )
            StickerRarity.EPIC -> listOf(
                ChimeNote(523.25, 0.00, 0.36, 0.28),
                ChimeNote(659.25, 0.09, 0.38, 0.30),
                ChimeNote(783.99, 0.18, 0.42, 0.32),
                ChimeNote(1174.66, 0.27, 0.56, 0.34),
            )
            StickerRarity.LEGENDARY -> listOf(
                ChimeNote(523.25, 0.00, 0.42, 0.28),
                ChimeNote(659.25, 0.08, 0.44, 0.30),
                ChimeNote(783.99, 0.16, 0.48, 0.32),
                ChimeNote(987.77, 0.24, 0.54, 0.34),
                ChimeNote(1046.50, 0.33, 0.68, 0.36),
            )
            StickerRarity.MYTHIC -> listOf(
                ChimeNote(523.25, 0.00, 0.48, 0.28),
                ChimeNote(659.25, 0.07, 0.50, 0.30),
                ChimeNote(783.99, 0.14, 0.54, 0.32),
                ChimeNote(987.77, 0.21, 0.58, 0.32),
                ChimeNote(1046.50, 0.29, 0.72, 0.36),
                ChimeNote(1567.98, 0.39, 0.80, 0.30),
            )
        }
        playSequence(notes)
    }

    fun playDailyGoalFanfare() {
        playSequence(
            listOf(
                ChimeNote(523.25, 0.00, 0.38, 0.28),
                ChimeNote(659.25, 0.09, 0.40, 0.30),
                ChimeNote(783.99, 0.18, 0.44, 0.32),
                ChimeNote(1046.50, 0.28, 0.65, 0.36),
            ),
        )
    }

    private fun playSequence(notes: List<ChimeNote>) {
        if (notes.isEmpty() || released.get()) return
        if (!isPlaying.compareAndSet(false, true)) return
        val now = System.nanoTime()
        val prev = lastPlayedNanos.get()
        if (now - prev < MIN_INTERVAL_NS || !lastPlayedNanos.compareAndSet(prev, now)) {
            isPlaying.set(false)
            return
        }
        val submitted = runCatching {
            executor.execute {
                try {
                    if (released.get()) return@execute
                    runCatching {
                        val pcmBytes = synthesizePcm16Bytes(notes)
                        playBytesBlocking(pcmBytes)
                    }
                } finally {
                    isPlaying.set(false)
                }
            }
        }
        if (submitted.isFailure) isPlaying.set(false)
    }

    private fun playBytesBlocking(pcmBytes: ByteArray) {
        if (pcmBytes.isEmpty() || released.get()) return
        val format = AudioFormat(SAMPLE_RATE.toFloat(), 16, 1, true, false)
        val info = DataLine.Info(SourceDataLine::class.java, format)
        if (!AudioSystem.isLineSupported(info)) return
        val line = (AudioSystem.getLine(info) as? SourceDataLine) ?: return
        try {
            line.open(format)
            line.start()
            line.write(pcmBytes, 0, pcmBytes.size)
            line.drain()
        } finally {
            runCatching { line.stop() }
            runCatching { line.close() }
        }
    }

    override fun close() {
        released.set(true)
        isPlaying.set(false)
        runCatching { executor.shutdownNow() }
    }

    private data class ChimeNote(
        val freqHz: Double,
        val startSec: Double,
        val durationSec: Double,
        val amplitude: Double,
    )

    companion object {
        private const val SAMPLE_RATE = 44_100
        private const val MIN_INTERVAL_NS = 600_000_000L

        private fun synthesizePcm16Bytes(notes: List<ChimeNote>): ByteArray {
            val totalSec = (notes.maxOfOrNull { it.startSec + it.durationSec } ?: 0.5).coerceIn(0.1, 1.8)
            val totalSamples = (totalSec * SAMPLE_RATE).toInt()
            val mix = DoubleArray(totalSamples)
            val twoPi = 2.0 * PI
            for (n in notes) {
                val startIdx = (n.startSec * SAMPLE_RATE).toInt().coerceIn(0, totalSamples - 1)
                val durSamples = (n.durationSec * SAMPLE_RATE).toInt().coerceAtLeast(1)
                val endIdx = (startIdx + durSamples).coerceAtMost(totalSamples)
                val attackSamples = (0.008 * SAMPLE_RATE).toInt().coerceAtLeast(1)
                for (i in startIdx until endIdx) {
                    val local = i - startIdx
                    val t = local.toDouble() / SAMPLE_RATE
                    val envAttack = if (local < attackSamples) local.toDouble() / attackSamples else 1.0
                    val envDecay = exp(-t * (6.2 / n.durationSec.coerceAtLeast(0.2)))
                    val wave = 0.72 * sin(twoPi * n.freqHz * t) +
                        0.20 * sin(twoPi * (n.freqHz * 2.0) * t) * exp(-t * 4.0) +
                        0.08 * sin(twoPi * (n.freqHz * 3.0) * t) * exp(-t * 8.0)
                    mix[i] += wave * n.amplitude * envAttack * envDecay
                }
            }
            val bytes = ByteArray(totalSamples * 2)
            val tailFade = (0.015 * SAMPLE_RATE).toInt().coerceAtLeast(1)
            for (i in 0 until totalSamples) {
                var v = mix[i]
                if (i >= totalSamples - tailFade) v *= (totalSamples - i).toDouble() / tailFade
                val s = (v.coerceIn(-0.92, 0.92) * Short.MAX_VALUE).toInt().toShort()
                bytes[i * 2] = (s.toInt() and 0xFF).toByte()
                bytes[i * 2 + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
            }
            return bytes
        }
    }
}
