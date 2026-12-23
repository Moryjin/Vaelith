package com.moryjin.moriyumi.media

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale

data class VoiceRecordingResult(
    val filePath: String,
    val fileName: String,
    val sizeBytes: Long,
    val durationSec: Int,
)

class VoiceNoteRecorderPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val voiceDir = File(appContext.filesDir, "moriyumi_voice").apply { mkdirs() }
    private var recorder: MediaRecorder? = null
    private var activeFile: File? = null
    private var startedAtMs: Long = 0L
    private var player: MediaPlayer? = null

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _playingUri = MutableStateFlow<String?>(null)
    val playingUri: StateFlow<String?> = _playingUri.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    fun currentPositionMs(): Int = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0).coerceAtLeast(0)

    fun totalDurationMs(): Int = runCatching { player?.duration ?: 0 }.getOrDefault(0).coerceAtLeast(0)

    fun seekToMs(targetMs: Int) {
        val active = player ?: return
        runCatching {
            val dur = active.duration.coerceAtLeast(0)
            val safe = targetMs.coerceIn(0, (dur - 50).coerceAtLeast(0))
            active.seekTo(safe)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.5f)
        _playbackSpeed.value = clamped
        val active = player ?: return
        applySpeedToPlayer(active, clamped)
    }

    fun cyclePlaybackSpeed(): Float {
        val next = when {
            _playbackSpeed.value < 0.9f -> 1.0f
            _playbackSpeed.value < 1.3f -> 1.5f
            _playbackSpeed.value < 1.8f -> 2.0f
            else -> 0.75f
        }
        setPlaybackSpeed(next)
        return next
    }

    private fun applySpeedToPlayer(mp: MediaPlayer, speed: Float) {
        runCatching {
            val params = runCatching { mp.playbackParams }.getOrElse { PlaybackParams() }
            params.speed = speed
            mp.playbackParams = params
        }
    }

    fun currentRecordingElapsedSec(): Int =
        if (_isRecording.value && startedAtMs > 0L) ((System.currentTimeMillis() - startedAtMs) / 1000L).toInt().coerceAtLeast(0) else 0

    internal fun isSafeAudioSource(pathOrUri: String): Boolean =
        isSafeAudioSourcePath(pathOrUri, File(appContext.filesDir, "moriyumi_voice"), appContext.packageName)

    fun playOrSeekTo(pathOrUri: String, targetSeconds: Int) {
        if (!isSafeAudioSource(pathOrUri)) return
        val targetMs = secondsToSeekMs(targetSeconds)
        val activePlayer = player
        if (_playingUri.value == pathOrUri && activePlayer != null) {
            runCatching {
                val safeTarget = targetMs.coerceAtMost((activePlayer.duration - 100).coerceAtLeast(0))
                activePlayer.seekTo(safeTarget)
                if (!activePlayer.isPlaying) activePlayer.start()
            }
            return
        }
        stopPlayback()
        var created: MediaPlayer? = null
        runCatching {
            val mp = MediaPlayer()
            created = mp
            if (pathOrUri.startsWith("content://")) {
                mp.setDataSource(appContext, android.net.Uri.parse(pathOrUri))
            } else {
                mp.setDataSource(pathOrUri)
            }
            mp.setOnPreparedListener { ready ->
                if (player !== ready) {
                    runCatching { ready.release() }
                    return@setOnPreparedListener
                }
                applySpeedToPlayer(ready, _playbackSpeed.value)
                if (targetMs > 0 && targetMs < ready.duration) ready.seekTo(targetMs)
                ready.start()
            }
            mp.setOnErrorListener { _, _, _ ->
                stopPlayback()
                true
            }
            mp.setOnCompletionListener { stopPlayback() }
            mp.prepareAsync()
            player = mp
            _playingUri.value = pathOrUri
        }.onFailure {
            runCatching { created?.release() }
            player = null
            _playingUri.value = null
        }
    }

    fun startRecording(): Result<Unit> = runCatching {
        stopPlayback()
        // Release any already-active recorder cleanly before starting a new recording
        recorder?.let { existing ->
            runCatching { existing.stop() }
            runCatching { existing.reset() }
            runCatching { existing.release() }
            recorder = null
            activeFile?.let { runCatching { it.delete() } }
            activeFile = null
            _isRecording.value = false
        }
        val out = File(voiceDir, "memo_${System.currentTimeMillis()}.m4a")
        @Suppress("DEPRECATION")
        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(appContext) else MediaRecorder()
        try {
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioEncodingBitRate(96_000)
            rec.setAudioSamplingRate(44_100)
            rec.setOutputFile(out.absolutePath)
            rec.prepare()
            rec.start()
            recorder = rec
            activeFile = out
            startedAtMs = System.currentTimeMillis()
            _isRecording.value = true
        } catch (t: Throwable) {
            runCatching { rec.reset() }
            runCatching { rec.release() }
            runCatching { out.delete() }
            recorder = null
            activeFile = null
            _isRecording.value = false
            throw t
        }
    }

    fun stopRecording(): Result<VoiceRecordingResult> = runCatching {
        val rec = recorder ?: error(tr("لا يوجد تسجيل نشط"))
        val out = activeFile ?: error(tr("ملف التسجيل مفقود"))
        val durationSec = ((System.currentTimeMillis() - startedAtMs) / 1000L).toInt().coerceAtLeast(1)
        val stopResult = runCatching { rec.stop() }
        runCatching { rec.release() }
        recorder = null
        activeFile = null
        _isRecording.value = false
        if (stopResult.isFailure || !out.exists() || out.length() <= 0L) {
            runCatching { out.delete() }
            stopResult.exceptionOrNull()?.let { throw it }
            error(tr("ملف التسجيل مفقود"))
        }
        VoiceRecordingResult(
            filePath = out.absolutePath,
            fileName = trf("مذكرة صوتية (%1\$sث)", durationSec),
            sizeBytes = out.length(),
            durationSec = durationSec,
        )
    }

    fun togglePlayback(pathOrUri: String) {
        if (_playingUri.value == pathOrUri) {
            stopPlayback()
            return
        }
        if (!isSafeAudioSource(pathOrUri)) return
        stopPlayback()
        var created: MediaPlayer? = null
        runCatching {
            val mp = MediaPlayer()
            created = mp
            if (pathOrUri.startsWith("content://")) {
                mp.setDataSource(appContext, android.net.Uri.parse(pathOrUri))
            } else {
                mp.setDataSource(pathOrUri)
            }
            mp.setOnPreparedListener { ready ->
                if (player !== ready) {
                    runCatching { ready.release() }
                    return@setOnPreparedListener
                }
                applySpeedToPlayer(ready, _playbackSpeed.value)
                ready.start()
            }
            mp.setOnErrorListener { _, _, _ ->
                stopPlayback()
                true
            }
            mp.setOnCompletionListener { stopPlayback() }
            mp.prepareAsync()
            player = mp
            _playingUri.value = pathOrUri
        }.onFailure {
            runCatching { created?.release() }
            player = null
            _playingUri.value = null
        }
    }

    fun stopPlayback() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        _playingUri.value = null
    }

    fun deleteVoiceFile(pathOrUri: String) {
        if (_playingUri.value == pathOrUri) {
            stopPlayback()
        }
        if (pathOrUri.startsWith("content://") || !isSafeAudioSource(pathOrUri)) return
        runCatching {
            val file = File(pathOrUri).canonicalFile
            val root = voiceDir.canonicalFile
            if (file.exists() && file.path.startsWith(root.path + File.separator)) {
                file.delete()
            }
        }
    }

    fun release() {
        runCatching { recorder?.release() }
        recorder = null
        stopPlayback()
    }

    companion object {
        fun secondsToSeekMs(targetSeconds: Int): Int =
            (targetSeconds.coerceAtLeast(0).toLong() * 1000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

        fun isSafeAudioSourcePath(
            pathOrUri: String,
            allowedRootDir: File,
            appPackageName: String? = null,
        ): Boolean {
            val trimmed = pathOrUri.trim()
            if (trimmed.isEmpty() || trimmed.indexOf('\u0000') >= 0) return false
            val lower = trimmed.lowercase(Locale.ROOT)
            if (lower.startsWith("content://")) {
                val rawAuthority = trimmed.substring("content://".length)
                    .substringBefore('/')
                    .substringBefore('?')
                    .substringBefore('#')
                    .substringAfterLast('@')
                    .substringBefore(':')
                    .lowercase(Locale.ROOT)
                if (rawAuthority.isBlank()) return false
                if (!appPackageName.isNullOrBlank()) {
                    val pkg = appPackageName.lowercase(Locale.ROOT)
                    if (rawAuthority == pkg || rawAuthority.startsWith("$pkg.")) return false
                }
                return true
            }
            if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("file://")) return false
            val file = runCatching { File(trimmed).canonicalFile }.getOrNull() ?: return false
            val allowedRoot = runCatching { allowedRootDir.canonicalFile }.getOrNull() ?: return false
            return file.path.startsWith(allowedRoot.path + File.separator) || file.path == allowedRoot.path
        }
    }
}

class MoriyumiTtsEngine(context: Context) {
    private var ready = false
    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val tts = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
    }.apply {
        setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    _isSpeaking.value = false
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    _isSpeaking.value = false
                }
            },
        )
    }

    fun speak(text: String) {
        if (!ready || text.isBlank()) {
            _isSpeaking.value = false
            return
        }
        val hasArabic = text.any { it in '\u0600'..'\u06FF' }
        tts.language = if (hasArabic) Locale("ar") else Locale.US
        val result = tts.speak(text.take(3500), TextToSpeech.QUEUE_FLUSH, null, "moriyumi_tts")
        _isSpeaking.value = result == TextToSpeech.SUCCESS
    }

    fun stop() {
        _isSpeaking.value = false
        runCatching { tts.stop() }
    }

    fun release() {
        _isSpeaking.value = false
        runCatching { tts.stop(); tts.shutdown() }
    }
}
