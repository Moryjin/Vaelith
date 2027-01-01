package com.moryjin.vaelith.desktop.media

import com.moryjin.vaelith.desktop.platform.DesktopPlatform
import com.sun.jna.Platform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

data class SpeechDictationResult(
    val text: String?,
    val errorMessage: String? = null,
)

/**
 * 100% Offline Windows Speech-to-Text helper backed by built-in .NET `System.Speech.Recognition`.
 * Zero internet usage, zero external dependencies; degrades gracefully when no speech pack is installed.
 */
object WindowsSpeechToTextEngine {

    suspend fun recognizeOnce(timeoutSec: Long = 12L): SpeechDictationResult = withContext(Dispatchers.IO) {
        if (DesktopPlatform.isLinux) {
            return@withContext SpeechDictationResult(
                null,
                "الإملاء الصوتي المباشر غير متوفر تلقائياً على لينكس — يمكنك تسجيل ملاحظة صوتية مباشرة من شريط الأدوات أو استخدام أداة الإملاء المدمجة في نظامك",
            )
        }
        if (!Platform.isWindows()) {
            return@withContext SpeechDictationResult(null, "الإملاء الصوتي المحلي متاح على نظام ويندوز فقط")
        }
        val psScript = """
            try {
                try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch {}
                Add-Type -AssemblyName System.Speech -ErrorAction Stop
                ${'$'}installed = [System.Speech.Recognition.SpeechRecognitionEngine]::InstalledRecognizers()
                if (-not ${'$'}installed -or ${'$'}installed.Count -eq 0) {
                    Write-Error 'NO_SPEECH_RECOGNIZER'
                    exit 3
                }
                ${'$'}uiCulture = [System.Globalization.CultureInfo]::CurrentUICulture
                ${'$'}chosen = ${'$'}installed | Where-Object { ${'$'}_.Culture.TwoLetterISOLanguageName -eq ${'$'}uiCulture.TwoLetterISOLanguageName } | Select-Object -First 1
                if (-not ${'$'}chosen) { ${'$'}chosen = ${'$'}installed | Select-Object -First 1 }
                ${'$'}rec = New-Object System.Speech.Recognition.SpeechRecognitionEngine(${'$'}chosen)
                try {
                    ${'$'}rec.LoadGrammar((New-Object System.Speech.Recognition.DictationGrammar))
                    ${'$'}rec.SetInputToDefaultAudioDevice()
                    ${'$'}rec.InitialSilenceTimeout = [TimeSpan]::FromSeconds(5)
                    ${'$'}rec.EndSilenceTimeout = [TimeSpan]::FromSeconds(1.2)
                    ${'$'}res = ${'$'}rec.Recognize([TimeSpan]::FromSeconds($timeoutSec))
                    if (${'$'}res -and ${'$'}res.Text) {
                        Write-Output (${'$'}res.Text.Trim())
                    }
                } finally {
                    ${'$'}rec.Dispose()
                }
            } catch {
                Write-Error (${'$'}_.Exception.Message)
                exit 2
            }
        """.trimIndent()

        runCatching {
            val proc = ProcessBuilder(
                "powershell.exe",
                "-NoProfile",
                "-NonInteractive",
                "-ExecutionPolicy",
                "Bypass",
                "-Command",
                psScript,
            ).start()
            // Drain stdout & stderr concurrently before waitFor() so large stderr output never deadlocks the pipe
            var outBytes = ByteArray(0)
            var errBytes = ByteArray(0)
            val outReader = Thread { outBytes = runCatching { proc.inputStream.readBytes() }.getOrDefault(ByteArray(0)) }.apply { isDaemon = true; start() }
            val errReader = Thread { errBytes = runCatching { proc.errorStream.readBytes() }.getOrDefault(ByteArray(0)) }.apply { isDaemon = true; start() }
            val finished = proc.waitFor(timeoutSec + 4L, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                outReader.join(500)
                errReader.join(500)
                return@withContext SpeechDictationResult(null, "انتهى وقت الاستماع دون التقاط صوت واضح")
            }
            outReader.join(1000)
            errReader.join(1000)
            val outText = outBytes.toString(StandardCharsets.UTF_8).trim()
            val errText = errBytes.toString(StandardCharsets.UTF_8).trim()
            when {
                outText.isNotEmpty() -> SpeechDictationResult(
                    com.moryjin.moriyumi.core.data.VoicePunctuationProcessor.process(outText),
                )
                proc.exitValue() != 0 -> SpeechDictationResult(
                    null,
                    "تعذّر تشغيل الإملاء المحلي (تأكد من وجود ميكروفون وحزمة التعرف الصوتي في ويندوز، أو استخدم Win + H)",
                )
                errText.isNotEmpty() -> SpeechDictationResult(null, errText.take(140))
                else -> SpeechDictationResult(null, "لم يتم التقاط كلام واضح — جرّب التحدث بوضوح أو اضغط Win + H")
            }
        }.getOrElse {
            SpeechDictationResult(null, "تعذّر بدء الإملاء الصوتي: ${it.message ?: "خطأ غير متوقع"}")
        }
    }
}
