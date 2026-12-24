package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.ChecklistItem
import com.moryjin.moriyumi.core.model.MoriyumiBackupBundle
import com.moryjin.moriyumi.core.model.MoriyumiSettings
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.NoteKind
import com.moryjin.moriyumi.core.model.NoteSnapshot
import com.moryjin.moriyumi.core.model.VaelithMotionPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class VaelithFeatureIntegrationAuditTest {

    @Test
    fun checklistNotesExportNonEmptyTasksToObsidianZipAndBookMarkdown() {
        val checklistNote = NoteItem(
            id = "chk-1",
            title = "Shopping List",
            content = "",
            noteKind = NoteKind.CHECKLIST,
            checklistItems = listOf(
                ChecklistItem("i1", "Buy coffee", isDone = true),
                ChecklistItem("i2", "Write chapter 5", isDone = false),
            ),
        )

        val md = MoriyumiMarkdownVaultEngine.exportMarkdownWithFrontmatter(
            checklistNote.title,
            checklistNote.content,
            checklistNote.checklistItems,
        )
        assertTrue(md.contains("- [x] Buy coffee"))
        assertTrue(md.contains("- [ ] Write chapter 5"))

        val zipOut = ByteArrayOutputStream()
        MoriyumiMarkdownVaultEngine.exportVaultAsObsidianZip(listOf(checklistNote), emptyList(), zipOut)
        var foundZipContent = ""
        ZipInputStream(ByteArrayInputStream(zipOut.toByteArray())).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.name.endsWith(".md")) {
                    foundZipContent = zis.readBytes().toString(Charsets.UTF_8)
                }
                zis.closeEntry()
            }
        }
        assertTrue(foundZipContent.contains("- [x] Buy coffee"))
        assertTrue(foundZipContent.contains("- [ ] Write chapter 5"))

        val bookMd = BookCompilerEngine.compileToMarkdown("My Book", "Author", listOf(checklistNote))
        assertTrue(bookMd.contains("- [x] Buy coffee"))
        assertTrue(bookMd.contains("- [ ] Write chapter 5"))
    }

    @Test
    fun motionPresetReducedIsReachableAndDistinctFromOff() {
        val full = MoriyumiSettings(motionPreset = VaelithMotionPreset.FULL.name, reduceMotion = false)
        val reduced = MoriyumiSettings(motionPreset = VaelithMotionPreset.REDUCED.name, reduceMotion = false)
        val off = MoriyumiSettings(motionPreset = VaelithMotionPreset.OFF.name, reduceMotion = true)
        val legacyReducedFlag = MoriyumiSettings(motionPreset = VaelithMotionPreset.FULL.name, reduceMotion = true)

        assertEquals(VaelithMotionPreset.FULL, full.resolvedMotionPreset)
        assertEquals(VaelithMotionPreset.REDUCED, reduced.resolvedMotionPreset)
        assertEquals(VaelithMotionPreset.OFF, off.resolvedMotionPreset)
        assertEquals(VaelithMotionPreset.OFF, legacyReducedFlag.resolvedMotionPreset)
    }

    @Test
    fun backupBundleRoundTripsSnapshotsAndDecodesLegacyBundlesWithoutSnapshots() {
        val snap = NoteSnapshot(
            id = "snap-1",
            noteId = "n-1",
            title = "Draft v1",
            content = "Opening scene",
            savedAtMs = 1_700_000_000_000L,
        )
        val encoded = MoriyumiBackupEngine.encode(
            MoriyumiBackupBundle(
                version = 7,
                snapshots = listOf(snap),
            ),
        )
        val decoded = MoriyumiBackupEngine.decode(encoded).getOrThrow()
        assertEquals(1, decoded.snapshots.size)
        assertEquals("Draft v1", decoded.snapshots.first().title)

        // Legacy JSON missing "snapshots" key must still decode cleanly
        val legacy = MoriyumiBackupEngine.decode("""{"version":7,"notes":[]}""").getOrThrow()
        assertTrue(legacy.snapshots.isEmpty())
    }
}
