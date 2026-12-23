package com.moryjin.vaelith.desktop.media

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicBoolean
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.TargetDataLine

/**
 * Local microphone voice recorder writing standard 16-bit 44.1kHz mono RIFF/WAV files.
 */
class DesktopAudioRecorder : AutoCloseable {

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val lock = Any()
    private val closed = AtomicBoolean(false)
    private var captureLine: TargetDataLine? = null
    private var captureThread: Thread? = null
    private var targetPath: Path? = null
    private var pcmBuffer: ByteArrayOutputStream? = null
    private var startedAtMs: Long = 0L

    fun startRecording(targetWav: Path): Boolean {
        if (closed.get()) return false
        synchronized(lock) {
            if (_isRecording.value) return false
            var openedLine: TargetDataLine? = null
            return runCatching {
                val format = AudioFormat(SAMPLE_RATE.toFloat(), BITS_PER_SAMPLE, CHANNELS, true, false)
                val line = AudioSystem.getTargetDataLine(format)
                openedLine = line
                line.open(format)
                line.start()

                val baos = ByteArrayOutputStream()
                captureLine = line
                pcmBuffer = baos
                targetPath = targetWav
                startedAtMs = System.currentTimeMillis()
                _isRecording.value = true

                captureThread = Thread({
                    val chunk = ByteArray(4096)
                    var capturedBytes = 0L
                    try {
                        while (_isRecording.value && line.isOpen && capturedBytes < MAX_PCM_BYTES) {
                            val read = line.read(chunk, 0, chunk.size)
                            if (read > 0) {
                                synchronized(baos) { baos.write(chunk, 0, read) }
                                capturedBytes += read
                            }
                        }
                        if (capturedBytes >= MAX_PCM_BYTES) {
                            _isRecording.value = false
                            runCatching { line.stop() }
                            runCatching { line.close() }
                        }
                    } catch (_: Throwable) {
                        // Line closed during stopRecording()
                    }
                }, "Vaelith-VoiceRecorder").apply {
                    isDaemon = true
                    start()
                }
                true
            }.getOrElse {
                runCatching { openedLine?.stop() }
                runCatching { openedLine?.close() }
                captureLine = null
                pcmBuffer = null
                targetPath = null
                _isRecording.value = false
                false
            }
        }
    }

    /**
     * Stops active microphone recording, writes the RIFF/WAV file atomically, and returns duration in seconds.
     */
    fun stopRecording(): Int {
        synchronized(lock) {
            if (!_isRecording.value) return 0
            _isRecording.value = false
            val line = captureLine
            captureLine = null
            runCatching {
                line?.stop()
                line?.close()
            }
            val worker = captureThread
            captureThread = null
            runCatching { worker?.join(1500L) }

            val outPath = targetPath
            val baos = pcmBuffer
            targetPath = null
            pcmBuffer = null

            val pcmBytes = if (baos != null) synchronized(baos) { baos.toByteArray() } else ByteArray(0)
            var writeSucceeded = false
            if (outPath != null && pcmBytes.isNotEmpty()) {
                writeSucceeded = runCatching {
                    outPath.parent?.let { Files.createDirectories(it) }
                    val wav = wrapPcmAsWav(pcmBytes, SAMPLE_RATE, CHANNELS, BITS_PER_SAMPLE)
                    Files.write(outPath, wav)
                }.isSuccess
            }
            if (!writeSucceeded) return 0
            val bytesPerSecond = SAMPLE_RATE * CHANNELS * (BITS_PER_SAMPLE / 8)
            val fromPcm = if (pcmBytes.isNotEmpty()) (pcmBytes.size / bytesPerSecond).coerceAtLeast(1) else 0
            val elapsedSec = ((System.currentTimeMillis() - startedAtMs) / 1000L).toInt().coerceAtLeast(1)
            return if (fromPcm > 0) fromPcm else elapsedSec
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        if (_isRecording.value) {
            stopRecording()
        }
    }

    companion object {
        const val SAMPLE_RATE = 44_100
        const val CHANNELS = 1
        const val BITS_PER_SAMPLE = 16
        private const val MAX_PCM_BYTES = 64L * 1024L * 1024L // ~12 min mono 44.1kHz cap to protect RAM

        fun wrapPcmAsWav(
            pcmData: ByteArray,
            sampleRate: Int = SAMPLE_RATE,
            channels: Int = CHANNELS,
            bitsPerSample: Int = BITS_PER_SAMPLE,
        ): ByteArray {
            val byteRate = sampleRate * channels * (bitsPerSample / 8)
            val blockAlign = channels * (bitsPerSample / 8)
            val dataSize = pcmData.size
            val out = ByteArray(44 + dataSize)
            val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
            bb.put("RIFF".toByteArray(Charsets.US_ASCII))
            bb.putInt(36 + dataSize)
            bb.put("WAVE".toByteArray(Charsets.US_ASCII))
            bb.put("fmt ".toByteArray(Charsets.US_ASCII))
            bb.putInt(16) // PCM subchunk size
            bb.putShort(1) // AudioFormat = PCM
            bb.putShort(channels.toShort())
            bb.putInt(sampleRate)
            bb.putInt(byteRate)
            bb.putShort(blockAlign.toShort())
            bb.putShort(bitsPerSample.toShort())
            bb.put("data".toByteArray(Charsets.US_ASCII))
            bb.putInt(dataSize)
            bb.put(pcmData)
            return out
        }
    }
}
