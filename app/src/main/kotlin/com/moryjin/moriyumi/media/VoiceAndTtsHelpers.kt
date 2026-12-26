package com.moryjin.moriyumi.media

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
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
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val voiceDir = File(appContext.filesDir, "moriyumi_voice").apply { mkdirs() }
    private var recorder: MediaRecorder? = null
    private var activeFile: File? = null
    private var startedAtMs: Long = 0L
    private var player: MediaPlayer? = null
    @Volatile private var isPrepared: Boolean = false
    private var activeFocusRequest: AudioFocusRequest? = null

    private val speechAudioAttrs: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            stopPlayback()
        }
    }

    private fun requestTransientFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            abandonTransientFocus()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(speechAudioAttrs)
                .setOnAudioFocusChangeListener(focusListener)
                .build()
            activeFocusRequest = req
            runCatching { am.requestAudioFocus(req) }
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                am.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            }
        }
    }

    private fun abandonTransientFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activeFocusRequest?.let { req -> runCatching { am.abandonAudioFocusRequest(req) } }
            activeFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            runCatching { am.abandonAudioFocus(focusListener) }
        }
    }

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _playingUri = MutableStateFlow<String?>(null)
    val playingUri: StateFlow<String?> = _playingUri.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    fun currentPositionMs(): Int {
        val active = player ?: return 0
        if (!isPrepared) return 0
        return runCatching { active.currentPosition }.getOrDefault(0).coerceAtLeast(0)
    }

    fun totalDurationMs(): Int {
        val active = player ?: return 0
        if (!isPrepared) return 0
        return runCatching { active.duration }.getOrDefault(0).coerceAtLeast(0)
    }

    fun seekToMs(targetMs: Int) {
        val active = player ?: return
        if (!isPrepared) return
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
        if (!isPrepared) return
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
        if (_playingUri.value == pathOrUri && activePlayer != null && isPrepared) {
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
            requestTransientFocus()
            val mp = MediaPlayer()
            created = mp
            mp.setAudioAttributes(speechAudioAttrs)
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
                isPrepared = true
                applySpeedToPlayer(ready, _playbackSpeed.value)
                if (targetMs > 0 && targetMs < ready.duration) ready.seekTo(targetMs)
                ready.start()
            }
            mp.setOnErrorListener { _, _, _ ->
                stopPlayback()
                true
            }
            mp.setOnCompletionListener { stopPlayback() }
            isPrepared = false
            player = mp
            _playingUri.value = pathOrUri
            mp.prepareAsync()
        }.onFailure {
            runCatching { created?.release() }
            isPrepared = false
            player = null
            _playingUri.value = null
            abandonTransientFocus()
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
        requestTransientFocus()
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
            abandonTransientFocus()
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
        abandonTransientFocus()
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
            requestTransientFocus()
            val mp = MediaPlayer()
            created = mp
            mp.setAudioAttributes(speechAudioAttrs)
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
                isPrepared = true
                applySpeedToPlayer(ready, _playbackSpeed.value)
                ready.start()
            }
            mp.setOnErrorListener { _, _, _ ->
                stopPlayback()
                true
            }
            mp.setOnCompletionListener { stopPlayback() }
            isPrepared = false
            player = mp
            _playingUri.value = pathOrUri
            mp.prepareAsync()
        }.onFailure {
            runCatching { created?.release() }
            isPrepared = false
            player = null
            _playingUri.value = null
            abandonTransientFocus()
        }
    }

    fun stopPlayback() {
        val wasPrepared = isPrepared
        isPrepared = false
        val active = player
        player = null
        _playingUri.value = null
        if (active != null) {
            if (wasPrepared) runCatching { active.stop() }
            runCatching { active.release() }
        }
        if (!_isRecording.value) abandonTransientFocus()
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
        recorder?.let { rec ->
            runCatching { rec.stop() }
            runCatching { rec.reset() }
            runCatching { rec.release() }
        }
        recorder = null
        activeFile?.let { runCatching { it.delete() } }
        activeFile = null
        _isRecording.value = false
        stopPlayback()
        abandonTransientFocus()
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
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    @Volatile private var ready = false
    @Volatile private var released = false
    @Volatile private var pendingText: String? = null
    private var ttsFocusRequest: AudioFocusRequest? = null
    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val ttsAttrs: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }

    private fun requestDuckFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            abandonDuckFocus()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(ttsAttrs)
                .build()
            ttsFocusRequest = req
            runCatching { am.requestAudioFocus(req) }
        } else {
            @Suppress("DEPRECATION")
            runCatching { am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK) }
        }
    }

    private fun abandonDuckFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ttsFocusRequest?.let { req -> runCatching { am.abandonAudioFocusRequest(req) } }
            ttsFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            runCatching { am.abandonAudioFocus(null) }
        }
    }

    private var tts: TextToSpeech? = TextToSpeech(appContext) { status ->
        if (released) return@TextToSpeech
        ready = status == TextToSpeech.SUCCESS
        if (ready) {
            val queued = pendingText
            pendingText = null
            if (!queued.isNullOrBlank()) speakNow(queued)
        } else {
            pendingText = null
            _isSpeaking.value = false
        }
    }.apply {
        runCatching { setAudioAttributes(ttsAttrs) }
        setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                    abandonDuckFocus()
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                    abandonDuckFocus()
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    _isSpeaking.value = false
                    abandonDuckFocus()
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    _isSpeaking.value = false
                    abandonDuckFocus()
                }
            },
        )
    }

    private fun speakNow(text: String) {
        val engine = tts ?: return
        if (released || !ready || text.isBlank()) {
            _isSpeaking.value = false
            return
        }
        runCatching {
            requestDuckFocus()
            val hasArabic = text.any { it in '\u0600'..'\u06FF' }
            engine.language = if (hasArabic) Locale("ar") else Locale.US
            val result = engine.speak(text.take(3500), TextToSpeech.QUEUE_FLUSH, null, "moriyumi_tts")
            val ok = result == TextToSpeech.SUCCESS
            _isSpeaking.value = ok
            if (!ok) abandonDuckFocus()
        }.onFailure {
            _isSpeaking.value = false
            abandonDuckFocus()
        }
    }

    fun speak(text: String) {
        if (released || text.isBlank()) {
            _isSpeaking.value = false
            return
        }
        if (!ready) {
            pendingText = text
            return
        }
        speakNow(text)
    }

    fun stop() {
        pendingText = null
        _isSpeaking.value = false
        runCatching { tts?.stop() }
        abandonDuckFocus()
    }

    fun release() {
        released = true
        ready = false
        pendingText = null
        _isSpeaking.value = false
        val engine = tts
        tts = null
        runCatching { engine?.stop(); engine?.shutdown() }
        abandonDuckFocus()
    }
}
