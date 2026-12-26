package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.ChecklistItem
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.WorldContinentPolygons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.hypot

class VaelithNeonCoreEnginesTest {

    @Test
    fun allNeonSoundscapesAndThreeTrackMixerProduceWarmNonZeroFiniteAudio() {
        val synth = VaelithAmbientSynthesizer(seed = 12345L)
        val newKinds = listOf(
            AmbientSoundKind.VINTAGE_AC,
            AmbientSoundKind.CEILING_FAN,
            AmbientSoundKind.NIGHT_TRAIN,
            AmbientSoundKind.QUIET_TYPEWRITER,
            AmbientSoundKind.FIREPLACE,
        )
        for (kind in newKinds) {
            synth.reset(kind, seed = 99L)
            val warmup = ShortArray(2048 * 2)
            synth.fillStereoPcm16(kind, warmup, 2048, volume = 0.85f)
            val block = ShortArray(2048 * 2)
            synth.fillStereoPcm16(kind, block, 2048, volume = 0.85f)
            val peak = block.maxOf { abs(it.toInt()) }
            assertTrue("Expected audible non-zero output for $kind, peak=$peak", peak > 300)
            assertTrue("Expected clean headroom without hard clipping for $kind, peak=$peak", peak < 32500)
        }

        val mixer = VaelithSoundscapeMixer()
        val mixOut = ShortArray(2048 * 2)
        val layers = listOf(
            SoundscapeLayer(AmbientSoundKind.VINTAGE_AC, 0.8f),
            SoundscapeLayer(AmbientSoundKind.SOFT_RAIN, 0.55f),
            SoundscapeLayer(AmbientSoundKind.FIREPLACE, 0.45f),
        )
        // Warm past fade-in
        mixer.fillMixedStereoPcm16(layers, mixOut, 2048, masterVolume = 0.9f)
        mixer.fillMixedStereoPcm16(layers, mixOut, 2048, masterVolume = 0.9f)
        val mixPeak = mixOut.maxOf { abs(it.toInt()) }
        assertTrue("3-track mixer should produce rich stereo audio, peak=$mixPeak", mixPeak > 500)

        // Sleep fade multiplier == 0 must yield digital silence
        mixer.fillMixedStereoPcm16(layers, mixOut, 2048, masterVolume = 0.9f, fadeMultiplier = 0f)
        assertTrue("Zero fade multiplier must silence output", mixOut.all { it.toInt() == 0 })
    }

    @Test
    fun sphericalContinentClipperNeverProducesNaNOrOutOfGlobeSpikesAcrossFullRotation() {
        val cx = 500f
        val cy = 500f
        val radius = 240f
        var nonEmptyCount = 0

        for (camLat in listOf(-60f, -30f, 0f, 25f, 60f)) {
            for (camLon in -180..150 step 30) {
                for (poly in WorldContinentPolygons.POLYGONS) {
                    val clipped = EarthGlobeClipper.projectAndClipPolygon(
                        latLonPolygon = poly,
                        camLatDeg = camLat,
                        camLonDeg = camLon.toFloat(),
                        cx = cx,
                        cy = cy,
                        radius = radius,
                    )
                    if (clipped.isNotEmpty()) {
                        nonEmptyCount++
                        assertTrue("Visible clipped polygon must have >=3 points", clipped.size >= 3)
                        for (pt in clipped) {
                            assertTrue("X must be finite", pt.x.isFinite())
                            assertTrue("Y must be finite", pt.y.isFinite())
                            val dist = hypot((pt.x - cx).toDouble(), (pt.y - cy).toDouble())
                            assertTrue(
                                "Clipped vertex must stay strictly inside/on globe radius ($dist <= ${radius + 1.5})",
                                dist <= radius + 1.5,
                            )
                        }
                    }
                }
            }
        }
        assertTrue("Continents should be visible across camera views", nonEmptyCount > 50)
    }

    @Test
    fun smartListEngineHandlesWordStyleRomanArabicAndEmojiListsCleanly() {
        assertEquals("IV", SmartListEngine.intToRoman(4))
        assertEquals("ix", SmartListEngine.intToRoman(9, lowercase = true))
        assertEquals(14, SmartListEngine.romanToInt("XIV"))
        assertNull(SmartListEngine.romanToInt("HELLO"))

        assertEquals("IV. ", SmartListEngine.nextLinePrefixOnEnter("III. الفصل الثالث"))
        assertEquals("v. ", SmartListEngine.nextLinePrefixOnEnter("iv. item four"))
        assertEquals("٤. ", SmartListEngine.nextLinePrefixOnEnter("٣. عنصر ثالث"))
        assertEquals("ج. ", SmartListEngine.nextLinePrefixOnEnter("ب. الفكرة الثانية"))
        assertEquals("✨ ", SmartListEngine.nextLinePrefixOnEnter("✨ هدف يومي"))
        assertEquals("  2. ", SmartListEngine.nextLinePrefixOnEnter("  1. nested item"))
        // Double-Enter exit on empty list line
        assertEquals("", SmartListEngine.nextLinePrefixOnEnter("IV. "))
        assertNull(SmartListEngine.nextLinePrefixOnEnter("سطر نص عادي بدون ترقيم"))

        val formatted = SmartListEngine.applyListToLines("الأول\nالثاني\nالثالث", WordListStyle.ROMAN_UPPER)
        assertEquals("I. الأول\nII. الثاني\nIII. الثالث", formatted)
    }

    @Test
    fun harakatPoetryDialogueAndVoicePunctuationEnginesWorkForArabicAndEnglish() {
        val vocalized = "عَلى قَدرِ أَهلِ العَزمِ"
        assertTrue(ArabicHarakatHelper.hasHarakat(vocalized))
        assertEquals("على قدر أهل العزم", ArabicHarakatHelper.stripHarakat(vocalized))

        assertEquals("— مرحباً بك", ArabicDialogueHelper.formatDialogueLine("مرحباً بك"))
        assertEquals("«فاليث»", ArabicDialogueHelper.wrapGuillemets("فاليث"))

        val verses = ArabicPoetryFormatter.parseVerses(
            "على قدر أهل العزم تأتي العزائم *** وتأتي على قدر الكرام المكارم\n" +
                "وتعظم في عين الصغير صغارها | وتصغر في عين العظيم العظائم",
        )
        assertEquals(2, verses.size)
        assertEquals("على قدر أهل العزم تأتي العزائم", verses[0].sadr)
        assertEquals("وتأتي على قدر الكرام المكارم", verses[0].ajuz)

        val arSpoken = "مرحبا يا أصدقاء فاصلة كيف الحال علامة استفهام سطر جديد هذا نص منظم نقطة"
        assertEquals("مرحبا يا أصدقاء، كيف الحال؟\nهذا نص منظم.", VoicePunctuationProcessor.process(arSpoken))

        val enSpoken = "Hello world comma how are you question mark new paragraph This is Vaelith period"
        assertEquals("Hello world, how are you?\n\nThis is Vaelith.", VoicePunctuationProcessor.process(enSpoken))
    }

    @Test
    fun vaelithPackageEngineRoundTripsPlainAndEncryptedAndRejectsTamperingAndZipSlip() {
        val note = NoteItem(
            id = "neon-note-1",
            title = "الفصل الأول — نيون",
            content = "هذا محتوى ملاحظة محفوظ بصيغة .vaelith الرسمية.",
            checklistItems = listOf(ChecklistItem("c1", "مراجعة الخطة", isDone = true)),
        )

        // 1. Plain package round-trip
        val plainBytes = VaelithNotePackageEngine.encodePackage(note, folderName = "الروايات", tagNames = listOf("نيون"))
        assertTrue(VaelithNotePackageEngine.isVaelithPackage(plainBytes))
        assertFalse(VaelithNotePackageEngine.isEncryptedPackage(plainBytes))
        val decodedPlain = VaelithNotePackageEngine.decodePackage(plainBytes).getOrThrow()
        assertEquals(note.title, decodedPlain.payload.note.title)
        assertEquals("الروايات", decodedPlain.payload.folderName)
        assertEquals(1, decodedPlain.payload.note.checklistItems.size)

        // 2. Encrypted AES-256-GCM package round-trip + wrong passphrase rejection
        val encBytes = VaelithNotePackageEngine.encodePackage(note, passphrase = "NeonStrongPass!2026")
        assertTrue(VaelithNotePackageEngine.isVaelithPackage(encBytes))
        assertTrue(VaelithNotePackageEngine.isEncryptedPackage(encBytes))
        val decodedEnc = VaelithNotePackageEngine.decodePackage(encBytes, passphrase = "NeonStrongPass!2026").getOrThrow()
        assertEquals(note.content, decodedEnc.payload.note.content)
        assertTrue(VaelithNotePackageEngine.decodePackage(encBytes, passphrase = "WrongPassword").isFailure)
        assertTrue(VaelithNotePackageEngine.decodePackage(encBytes, passphrase = null).isFailure)

        // 3. Zip-Slip hostile archive rejection
        val evilZip = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("../evil.txt"))
                zos.write("pwn".toByteArray())
                zos.closeEntry()
            }
            "VLTH1\nP\n".toByteArray(Charsets.UTF_8) + baos.toByteArray()
        }
        assertTrue("Hostile Zip-Slip archive must be rejected", VaelithNotePackageEngine.decodePackage(evilZip).isFailure)
        assertNotNull(VaelithNotePackageEngine.decodePackage(evilZip).exceptionOrNull())
    }
}
