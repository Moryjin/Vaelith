package com.moryjin.vaelith.desktop.media

import com.moryjin.vaelith.desktop.platform.DesktopPlatform
import com.sun.jna.Native
import com.sun.jna.Platform
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.LineEvent

data class AudioPlaybackState(
    val activePath: Path? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null,
)

/**
 * Native Windows audio player supporting Android `.m4a` (AAC/MP4), `.mp3`, `.aac`, and `.wav`
 * via Windows Media Foundation (`mfplay.dll` / `winmm.dll`) with zero external FFmpeg binaries
 * and pure `javax.sound.sampled` fallback for `.wav`.
 */
class WindowsMediaFoundationPlayer : AutoCloseable {

    private interface MfPlayLib : StdCallLibrary {
        fun MFPCreateMediaPlayer(
            pwszURL: WString?,
            fStartPlayback: Boolean,
            creationOptions: Int,
            pCallback: Pointer?,
            hWnd: Pointer?,
            ppMediaPlayer: PointerByReference,
        ): Int
    }

    private interface WinMmLib : StdCallLibrary {
        fun mciSendStringW(
            lpszCommand: WString,
            lpszReturnString: CharArray?,
            cchReturn: Int,
            hwndCallback: Pointer?,
        ): Int
    }

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    private val lock = Any()
    private val closed = AtomicBoolean(false)
    private var activeClip: Clip? = null
    private var linuxProcess: Process? = null
    private var mciOpen = false
    private val mciAlias = "vaelith_audio_${System.identityHashCode(this)}"

    private val winmm: WinMmLib? by lazy {
        if (!Platform.isWindows()) null
        else runCatching { Native.load("winmm", WinMmLib::class.java) }.getOrNull()
    }

    private val mfPlayAvailable: Boolean by lazy {
        if (!Platform.isWindows()) false
        else runCatching { Native.load("mfplay", MfPlayLib::class.java); true }.getOrDefault(false)
    }

    fun play(file: Path) {
        if (closed.get()) return
        synchronized(lock) {
            stopLocked(clearError = true)
            if (!Files.isRegularFile(file)) {
                _state.value = AudioPlaybackState(
                    activePath = file,
                    isPlaying = false,
                    errorMessage = "الملف الصوتي غير موجود: ${file.fileName}",
                )
                return
            }
            val ext = file.fileName.toString().substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (ext !in SUPPORTED_EXTENSIONS) {
                _state.value = AudioPlaybackState(
                    activePath = file,
                    isPlaying = false,
                    errorMessage = "صيغة صوتية غير مدعومة: .$ext",
                )
                return
            }

            // 1. Try native javax.sound.sampled for WAV first (lowest latency + exact seek/duration)
            if (ext == "wav" && tryPlayWavClipLocked(file)) {
                return
            }

            // 2. Use Windows native multimedia / Media Foundation pipeline (handles .m4a, .mp3, .aac, .wav)
            if (Platform.isWindows() && tryPlayWindowsNativeLocked(file)) {
                return
            }

            // 3. Use offline Linux audio CLI players (ffplay / mpv / gst-play-1.0 / paplay)
            if (DesktopPlatform.isLinux) {
                if (tryPlayLinuxNativeLocked(file)) {
                    return
                }
                _state.value = AudioPlaybackState(
                    activePath = file,
                    isPlaying = false,
                    errorMessage = "تعذّر تشغيل الملف الصوتي — ثبّت ffplay (ffmpeg) أو mpv أو gstreamer لتشغيل .$ext على لينكس",
                )
                return
            }

            _state.value = AudioPlaybackState(
                activePath = file,
                isPlaying = false,
                errorMessage = "تعذّر تشغيل الملف الصوتي عبر مشغّل ويندوز المدمج",
            )
        }
    }

    fun pause() {
        synchronized(lock) {
            activeClip?.let { clip ->
                if (clip.isRunning) {
                    clip.stop()
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        positionMs = clip.microsecondPosition / 1000L,
                    )
                }
                return
            }
            if (mciOpen) {
                sendMci("pause $mciAlias")
                _state.value = _state.value.copy(isPlaying = false, positionMs = queryMciLong("status $mciAlias position"))
            }
        }
    }

    fun resume() {
        synchronized(lock) {
            activeClip?.let { clip ->
                if (!clip.isRunning) {
                    clip.start()
                    _state.value = _state.value.copy(isPlaying = true)
                }
                return
            }
            if (mciOpen) {
                if (sendMci("resume $mciAlias") == 0 || sendMci("play $mciAlias") == 0) {
                    _state.value = _state.value.copy(isPlaying = true)
                }
            }
        }
    }

    fun seekTo(ms: Long) {
        val targetMs = ms.coerceAtLeast(0L)
        synchronized(lock) {
            activeClip?.let { clip ->
                val clampedUs = (targetMs * 1000L).coerceIn(0L, clip.microsecondLength)
                clip.microsecondPosition = clampedUs
                _state.value = _state.value.copy(positionMs = clampedUs / 1000L)
                return
            }
            if (mciOpen) {
                val maxDur = _state.value.durationMs
                val clampedMs = if (maxDur > 0L) targetMs.coerceIn(0L, maxDur) else targetMs
                val cmd = if (_state.value.isPlaying) "play $mciAlias from $clampedMs" else "seek $mciAlias to $clampedMs"
                if (sendMci(cmd) == 0) {
                    _state.value = _state.value.copy(positionMs = clampedMs)
                }
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            stopLocked(clearError = true)
            _state.value = AudioPlaybackState()
        }
    }

    private val mciExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "Vaelith-WinmmMci").apply { isDaemon = true }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        stop()
        runCatching { mciExecutor.shutdown() }
    }

    private fun tryPlayWavClipLocked(file: Path): Boolean {
        var clip: javax.sound.sampled.Clip? = null
        return runCatching {
            AudioSystem.getAudioInputStream(file.toFile()).use { ais ->
                val created = AudioSystem.getClip()
                clip = created
                created.open(ais)
                created.addLineListener { ev ->
                    if (ev.type == LineEvent.Type.STOP) {
                        synchronized(lock) {
                            if (activeClip === created && created.microsecondPosition >= created.microsecondLength) {
                                _state.value = _state.value.copy(
                                    isPlaying = false,
                                    positionMs = created.microsecondLength / 1000L,
                                )
                            }
                        }
                    }
                }
                created.start()
                activeClip = created
                _state.value = AudioPlaybackState(
                    activePath = file,
                    isPlaying = true,
                    positionMs = 0L,
                    durationMs = created.microsecondLength / 1000L,
                    errorMessage = null,
                )
                true
            }
        }.getOrElse {
            runCatching { clip?.close() }
            false
        }
    }

    private fun tryPlayWindowsNativeLocked(file: Path): Boolean {
        val absPath = file.toAbsolutePath().normalize().toString().replace("\"", "")
        // Use dedicated single-thread MCI dispatcher (Win32 MCI requires thread affinity for open/play/seek/close)
        if (winmm != null) {
            val openRc = sendMci("open \"$absPath\" type mpegvideo alias $mciAlias")
                .takeIf { it == 0 } ?: sendMci("open \"$absPath\" alias $mciAlias")
            if (openRc == 0) {
                mciOpen = true
                sendMci("set $mciAlias time format milliseconds")
                val durationMs = queryMciLong("status $mciAlias length").coerceAtLeast(0L)
                if (sendMci("play $mciAlias") == 0) {
                    _state.value = AudioPlaybackState(
                        activePath = file,
                        isPlaying = true,
                        positionMs = 0L,
                        durationMs = durationMs,
                        errorMessage = null,
                    )
                    return true
                }
                sendMci("close $mciAlias")
                mciOpen = false
            }
        }
        return false
    }

    private fun sendMci(command: String): Int {
        val mm = winmm ?: return -1
        return runCatching {
            mciExecutor.submit<Int> {
                mm.mciSendStringW(WString(command), null, 0, null)
            }.get(3, java.util.concurrent.TimeUnit.SECONDS)
        }.getOrDefault(-1)
    }

    private fun queryMciLong(command: String): Long {
        val mm = winmm ?: return 0L
        return runCatching {
            mciExecutor.submit<Long> {
                val buf = CharArray(128)
                val rc = mm.mciSendStringW(WString(command), buf, buf.size, null)
                if (rc != 0) 0L else String(buf).substringBefore('\u0000').trim().toLongOrNull() ?: 0L
            }.get(3, java.util.concurrent.TimeUnit.SECONDS)
        }.getOrDefault(0L)
    }

    private fun tryPlayLinuxNativeLocked(file: Path): Boolean {
        val cmd = LinuxMediaSupport.buildAudioPlayCommand(file.toAbsolutePath().normalize()) ?: return false
        return runCatching {
            val proc = ProcessBuilder(cmd)
                .redirectErrorStream(true)
                .start()
            linuxProcess = proc
            _state.value = AudioPlaybackState(
                activePath = file,
                isPlaying = true,
                positionMs = 0L,
                durationMs = 0L,
                errorMessage = null,
            )
            Thread({
                var exitCode = 0
                runCatching {
                    proc.inputStream.use { input ->
                        val buf = ByteArray(1024)
                        while (input.read(buf) != -1) {
                            // Drain output so child process never blocks on a full pipe
                        }
                    }
                    exitCode = proc.waitFor()
                }
                synchronized(lock) {
                    if (linuxProcess === proc) {
                        linuxProcess = null
                        _state.value = _state.value.copy(
                            isPlaying = false,
                            errorMessage = if (exitCode != 0) "تعذّر إكمال تشغيل الملف الصوتي على لينكس (رمز $exitCode)" else _state.value.errorMessage,
                        )
                    }
                }
            }, "Vaelith-LinuxAudioMonitor").apply {
                isDaemon = true
                start()
            }
            true
        }.getOrDefault(false)
    }

    private fun stopLocked(clearError: Boolean) {
        activeClip?.let { clip ->
            runCatching {
                clip.stop()
                clip.close()
            }
        }
        activeClip = null
        linuxProcess?.let { proc ->
            runCatching { proc.destroy() }
            runCatching { proc.waitFor(150L, java.util.concurrent.TimeUnit.MILLISECONDS) }
            runCatching {
                if (proc.isAlive) proc.destroyForcibly()
            }
        }
        linuxProcess = null
        if (mciOpen) {
            sendMci("stop $mciAlias")
            sendMci("close $mciAlias")
            mciOpen = false
        }
        if (clearError) {
            _state.value = _state.value.copy(isPlaying = false, errorMessage = null)
        }
    }

    companion object {
        val SUPPORTED_EXTENSIONS = setOf("m4a", "mp3", "wav", "aac", "ogg", "flac", "wma")
    }
}
