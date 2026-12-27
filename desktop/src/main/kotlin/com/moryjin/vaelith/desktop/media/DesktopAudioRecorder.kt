package com.moryjin.vaelith.desktop.media

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.TargetDataLine

/**
 * Local microphone voice recorder streaming standard 16-bit 44.1kHz mono RIFF/WAV files
 * directly to a temporary disk file (constant ~4 KB RAM footprint regardless of duration).
 */
class DesktopAudioRecorder : AutoCloseable {

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val lock = Any()
    private val closed = AtomicBoolean(false)
    private var captureLine: TargetDataLine? = null
    private var captureThread: Thread? = null
    private var targetPath: Path? = null
    private var stagingPath: Path? = null
    private var capturedBytes: Long = 0L
    private var startedAtMs: Long = 0L

    fun startRecording(targetWav: Path): Boolean {
        if (closed.get()) return false
        synchronized(lock) {
            if (_isRecording.value) return false
            var openedLine: TargetDataLine? = null
            var tempFile: Path? = null
            return runCatching {
                val format = AudioFormat(SAMPLE_RATE.toFloat(), BITS_PER_SAMPLE, CHANNELS, true, false)
                val line = AudioSystem.getTargetDataLine(format)
                openedLine = line
                line.open(format)

                val parentDir = targetWav.toAbsolutePath().normalize().parent
                if (parentDir != null) Files.createDirectories(parentDir)
                val staging = (parentDir ?: Path.of(".")).resolve("vaelith_rec_${UUID.randomUUID()}.wav.tmp")
                tempFile = staging
                // Reserve 44-byte WAV header at offset 0 so PCM streams directly to disk
                Files.write(staging, buildWavHeader(0, SAMPLE_RATE, CHANNELS, BITS_PER_SAMPLE))

                line.start()
                captureLine = line
                targetPath = targetWav
                stagingPath = staging
                capturedBytes = 0L
                startedAtMs = System.currentTimeMillis()
                _isRecording.value = true

                captureThread = Thread({
                    val chunk = ByteArray(4096)
                    var totalPcm = 0L
                    try {
                        RandomAccessFile(staging.toFile(), "rw").use { raf ->
                            raf.seek(44L)
                            while (_isRecording.value && line.isOpen && totalPcm < MAX_PCM_BYTES) {
                                val read = line.read(chunk, 0, chunk.size)
                                when {
                                    read > 0 -> {
                                        val toWrite = minOf(read.toLong(), MAX_PCM_BYTES - totalPcm).toInt()
                                        raf.write(chunk, 0, toWrite)
                                        totalPcm += toWrite
                                    }
                                    read == 0 -> Thread.sleep(5L)
                                    else -> break
                                }
                            }
                            synchronized(lock) { capturedBytes = totalPcm }
                            if (totalPcm > 0L) {
                                raf.seek(0L)
                                raf.write(buildWavHeader(totalPcm.toInt(), SAMPLE_RATE, CHANNELS, BITS_PER_SAMPLE))
                                raf.fd.sync()
                            }
                        }
                        if (totalPcm >= MAX_PCM_BYTES) {
                            synchronized(lock) {
                                if (_isRecording.value && stagingPath == staging) {
                                    _isRecording.value = false
                                    runCatching { line.stop() }
                                    runCatching { line.close() }
                                }
                            }
                        }
                    } catch (_: Throwable) {
                        synchronized(lock) { capturedBytes = totalPcm }
                    }
                }, "Vaelith-VoiceRecorder").apply {
                    isDaemon = true
                    start()
                }
                true
            }.getOrElse {
                runCatching { openedLine?.stop() }
                runCatching { openedLine?.close() }
                tempFile?.let { runCatching { Files.deleteIfExists(it) } }
                captureLine = null
                targetPath = null
                stagingPath = null
                capturedBytes = 0L
                _isRecording.value = false
                false
            }
        }
    }

    /**
     * Stops active microphone recording, finalizes the RIFF/WAV file atomically, and returns duration in seconds.
     */
    fun stopRecording(): Int {
        val worker: Thread?
        val outPath: Path?
        val staging: Path?
        val startMs: Long
        synchronized(lock) {
            if (!_isRecording.value && stagingPath == null) return 0
            _isRecording.value = false
            val line = captureLine
            captureLine = null
            runCatching {
                line?.stop()
                line?.close()
            }
            worker = captureThread
            captureThread = null
            outPath = targetPath
            staging = stagingPath
            targetPath = null
            stagingPath = null
            startMs = startedAtMs
        }
        runCatching { worker?.join(2000L) }

        val totalPcm = synchronized(lock) { capturedBytes }
        var writeSucceeded = false
        if (outPath != null && staging != null && totalPcm > 0L && Files.isRegularFile(staging)) {
            writeSucceeded = runCatching {
                outPath.parent?.let { Files.createDirectories(it) }
                // Ensure WAV header reflects exact bytes written even if worker was interrupted
                RandomAccessFile(staging.toFile(), "rw").use { raf ->
                    val actualPcm = (raf.length() - 44L).coerceAtLeast(0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                    if (actualPcm <= 0) return@runCatching false
                    raf.seek(0L)
                    raf.write(buildWavHeader(actualPcm, SAMPLE_RATE, CHANNELS, BITS_PER_SAMPLE))
                }
                Files.move(staging, outPath, StandardCopyOption.REPLACE_EXISTING)
                true
            }.getOrDefault(false)
        }
        if (!writeSucceeded && staging != null) {
            runCatching { Files.deleteIfExists(staging) }
            return 0
        }
        val bytesPerSecond = SAMPLE_RATE * CHANNELS * (BITS_PER_SAMPLE / 8)
        val fromPcm = if (totalPcm > 0L) (totalPcm / bytesPerSecond).toInt().coerceAtLeast(1) else 0
        val elapsedSec = ((System.currentTimeMillis() - startMs) / 1000L).toInt().coerceAtLeast(1)
        return if (fromPcm > 0) fromPcm else elapsedSec
    }

    /**
     * Aborts any active recording immediately and deletes the staging/unattached WAV file
     * (used on vault lock or app exit so no plaintext orphan WAV remains in `attachments/`).
     */
    fun cancelAndDiscard() {
        val worker: Thread?
        val staging: Path?
        val outPath: Path?
        synchronized(lock) {
            _isRecording.value = false
            val line = captureLine
            captureLine = null
            runCatching {
                line?.stop()
                line?.close()
            }
            worker = captureThread
            captureThread = null
            staging = stagingPath
            outPath = targetPath
            stagingPath = null
            targetPath = null
            capturedBytes = 0L
        }
        runCatching { worker?.join(1500L) }
        staging?.let { runCatching { Files.deleteIfExists(it) } }
        outPath?.let { runCatching { Files.deleteIfExists(it) } }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        cancelAndDiscard()
    }

    companion object {
        const val SAMPLE_RATE = 44_100
        const val CHANNELS = 1
        const val BITS_PER_SAMPLE = 16
        private const val MAX_PCM_BYTES = 64L * 1024L * 1024L // ~12 min mono 44.1kHz cap

        fun buildWavHeader(
            dataSize: Int,
            sampleRate: Int = SAMPLE_RATE,
            channels: Int = CHANNELS,
            bitsPerSample: Int = BITS_PER_SAMPLE,
        ): ByteArray {
            val byteRate = sampleRate * channels * (bitsPerSample / 8)
            val blockAlign = channels * (bitsPerSample / 8)
            val header = ByteArray(44)
            val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            bb.put("RIFF".toByteArray(Charsets.US_ASCII))
            bb.putInt(36 + dataSize)
            bb.put("WAVE".toByteArray(Charsets.US_ASCII))
            bb.put("fmt ".toByteArray(Charsets.US_ASCII))
            bb.putInt(16)
            bb.putShort(1)
            bb.putShort(channels.toShort())
            bb.putInt(sampleRate)
            bb.putInt(byteRate)
            bb.putShort(blockAlign.toShort())
            bb.putShort(bitsPerSample.toShort())
            bb.put("data".toByteArray(Charsets.US_ASCII))
            bb.putInt(dataSize)
            return header
        }

        fun wrapPcmAsWav(
            pcmData: ByteArray,
            sampleRate: Int = SAMPLE_RATE,
            channels: Int = CHANNELS,
            bitsPerSample: Int = BITS_PER_SAMPLE,
        ): ByteArray {
            val header = buildWavHeader(pcmData.size, sampleRate, channels, bitsPerSample)
            val out = ByteArray(header.size + pcmData.size)
            System.arraycopy(header, 0, out, 0, header.size)
            System.arraycopy(pcmData, 0, out, header.size, pcmData.size)
            return out
        }
    }
}
