package com.moryjin.vaelith.desktop.media

import com.moryjin.vaelith.desktop.platform.DesktopPlatform
import com.sun.jna.Platform
import com.sun.jna.platform.win32.COM.COMLateBindingObject
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.platform.win32.Variant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Windows SAPI (`SAPI.SpVoice`) Text-to-Speech bridge using JNA COM late binding.
 * Runs speech dispatch off the UI thread, supports immediate `stop()` purge, and degrades cleanly on headless hosts.
 */
class WindowsSapiTtsEngine : AutoCloseable {

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val closed = AtomicBoolean(false)
    private val generation = AtomicLong(0L)
    private val activeLinuxProcess = AtomicReference<Process?>(null)
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "Vaelith-SapiTts").apply { isDaemon = true }
    }

    private class SapiVoiceCom : COMLateBindingObject("SAPI.SpVoice", false) {
        fun speakAsync(text: String, flags: Int) {
            invoke("Speak", arrayOf(Variant.VARIANT(text), Variant.VARIANT(flags)))
        }

        fun waitUntilDone(timeoutMs: Int): Boolean {
            val res = invoke("WaitUntilDone", arrayOf(Variant.VARIANT(timeoutMs)))
            return res?.booleanValue() ?: true
        }
    }

    // COM object owned exclusively by the single STA worker thread
    private var comInitialized = false
    private var voice: SapiVoiceCom? = null

    fun speak(text: String): Boolean {
        val cleaned = text.trim().take(MAX_SPEECH_CHARS)
        if (cleaned.isEmpty() || closed.get()) return false
        if (DesktopPlatform.isLinux) {
            return speakLinux(cleaned)
        }
        if (!Platform.isWindows()) return false

        val myGen = generation.incrementAndGet()
        _isSpeaking.value = true
        runCatching {
            executor.execute {
                if (closed.get() || generation.get() != myGen) {
                    if (generation.get() == myGen) _isSpeaking.value = false
                    return@execute
                }
                try {
                    val spVoice = ensureVoiceOnWorkerThread() ?: run {
                        if (generation.get() == myGen) _isSpeaking.value = false
                        return@execute
                    }
                    // SVSFlagsAsync (1) | SVSFPurgeBeforeSpeak (2) | SVSFIsNotXML (8) = 11
                    spVoice.speakAsync(cleaned, SVS_FLAGS_ASYNC or SVS_FPURGE_BEFORE_SPEAK or SVS_FIS_NOT_XML)
                    // Poll in short 150ms slices so stop() / close() / next speak() NEVER deadlocks on the single STA thread!
                    var waitedMs = 0
                    while (waitedMs < MAX_WAIT_MS && !closed.get() && generation.get() == myGen) {
                        if (spVoice.waitUntilDone(150)) break
                        waitedMs += 150
                    }
                    if (closed.get() || generation.get() != myGen) {
                        runCatching { spVoice.speakAsync("", SVS_FLAGS_ASYNC or SVS_FPURGE_BEFORE_SPEAK or SVS_FIS_NOT_XML) }
                    }
                } catch (_: Throwable) {
                    // Degrade gracefully when no Windows voice is installed
                } finally {
                    if (generation.get() == myGen) {
                        _isSpeaking.value = false
                    }
                }
            }
        }.onFailure {
            if (generation.get() == myGen) _isSpeaking.value = false
        }
        return true
    }

    private fun speakLinux(cleaned: String): Boolean {
        val cmd = LinuxMediaSupport.buildTtsCommand(cleaned) ?: return false
        val myGen = generation.incrementAndGet()
        terminateLinuxProcess()
        _isSpeaking.value = true
        runCatching {
            executor.execute {
                if (closed.get() || generation.get() != myGen) {
                    if (generation.get() == myGen) _isSpeaking.value = false
                    return@execute
                }
                var proc: Process? = null
                try {
                    proc = ProcessBuilder(cmd)
                        .redirectErrorStream(true)
                        .start()
                    activeLinuxProcess.set(proc)
                    val drainThread = Thread({
                        runCatching {
                            proc.inputStream.use { input ->
                                val buf = ByteArray(1024)
                                while (input.read(buf) != -1) {
                                    // Drain child stdout/stderr
                                }
                            }
                        }
                    }, "Vaelith-LinuxTtsDrain").apply {
                        isDaemon = true
                        start()
                    }
                    var waitedMs = 0
                    while (waitedMs < MAX_WAIT_MS && !closed.get() && generation.get() == myGen) {
                        if (proc.waitFor(150L, TimeUnit.MILLISECONDS)) break
                        waitedMs += 150
                    }
                    if (closed.get() || generation.get() != myGen || proc.isAlive) {
                        runCatching { proc.destroy() }
                        runCatching { proc.waitFor(150L, TimeUnit.MILLISECONDS) }
                        runCatching { if (proc.isAlive) proc.destroyForcibly() }
                    }
                    runCatching { drainThread.join(500L) }
                } catch (_: Throwable) {
                    // Degrade gracefully when no offline Linux speech synthesizer is available
                } finally {
                    if (proc != null) {
                        activeLinuxProcess.compareAndSet(proc, null)
                    }
                    if (generation.get() == myGen) {
                        _isSpeaking.value = false
                    }
                }
            }
        }.onFailure {
            if (generation.get() == myGen) _isSpeaking.value = false
        }
        return true
    }

    private fun terminateLinuxProcess() {
        activeLinuxProcess.getAndSet(null)?.let { proc ->
            runCatching { proc.destroy() }
            runCatching { proc.waitFor(150L, TimeUnit.MILLISECONDS) }
            runCatching { if (proc.isAlive) proc.destroyForcibly() }
        }
    }

    fun stop() {
        generation.incrementAndGet()
        _isSpeaking.value = false
        terminateLinuxProcess()
        if (closed.get() || !Platform.isWindows()) return
        runCatching {
            executor.execute {
                runCatching {
                    voice?.speakAsync("", SVS_FLAGS_ASYNC or SVS_FPURGE_BEFORE_SPEAK or SVS_FIS_NOT_XML)
                }
            }
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        generation.incrementAndGet()
        _isSpeaking.value = false
        terminateLinuxProcess()
        runCatching {
            executor.execute {
                runCatching {
                    voice?.speakAsync("", SVS_FLAGS_ASYNC or SVS_FPURGE_BEFORE_SPEAK or SVS_FIS_NOT_XML)
                }
                runCatching { voice?.iDispatch?.Release() }
                voice = null
                if (comInitialized) {
                    runCatching { Ole32.INSTANCE.CoUninitialize() }
                    comInitialized = false
                }
            }
            executor.shutdown()
        }
    }

    private fun ensureVoiceOnWorkerThread(): SapiVoiceCom? {
        voice?.let { return it }
        return runCatching {
            if (!comInitialized) {
                Ole32.INSTANCE.CoInitializeEx(null, Ole32.COINIT_APARTMENTTHREADED)
                comInitialized = true
            }
            SapiVoiceCom().also { voice = it }
        }.getOrNull()
    }

    companion object {
        private const val SVS_FLAGS_ASYNC = 1
        private const val SVS_FPURGE_BEFORE_SPEAK = 2
        private const val SVS_FIS_NOT_XML = 8
        private const val MAX_SPEECH_CHARS = 4000
        private const val MAX_WAIT_MS = 300_000
    }
}
