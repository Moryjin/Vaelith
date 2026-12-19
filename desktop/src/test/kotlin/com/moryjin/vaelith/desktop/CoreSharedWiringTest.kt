package com.moryjin.vaelith.desktop

import com.moryjin.moriyumi.core.data.BookCompilerEngine
import com.moryjin.moriyumi.core.data.GraphPhysicsSolver
import com.moryjin.moriyumi.core.data.MoriyumiKnowledgeEngine
import com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreSharedWiringTest {

    @Test
    fun releaseInfoMatchesVaelith120() {
        assertEquals("1.2.0", MoriyumiReleaseInfo.VERSION_NAME)
        assertEquals("VÆLITH", MoriyumiReleaseInfo.BRAND_NAME)
        assertEquals("نيون", MoriyumiReleaseInfo.CODENAME_AR)
    }

    @Test
    fun securityEngineAesGcmHexRoundTripSucceedsOnJvm() {
        val plaintext = "مذكرة فاليث السرية — VÆLITH Desktop JVM Verification"
        val passphrase = "Vaelith-Strong-Passphrase-2026!"

        val envelope = MoriyumiSecurityEngine.encryptAesGcmHex(plaintext, passphrase)
        assertTrue(envelope.startsWith("MYV3:"))

        val decrypted = MoriyumiSecurityEngine.decryptAesGcmHex(envelope, passphrase)
        assertTrue("Expected successful AES-GCM decryption", decrypted.isSuccess)
        assertEquals(plaintext, decrypted.getOrThrow())
    }

    @Test
    fun bookCompilerCompilesTwoNotesIntoCombinedBookDocument() {
        val note1 = NoteItem(
            id = "ch-1",
            title = "الفصل الأول: البداية",
            content = "نص الفصل الأول في مخطوطة فاليث.",
        )
        val note2 = NoteItem(
            id = "ch-2",
            title = "الفصل الثاني: الأفق",
            content = "نص الفصل الثاني مع تفاصيل جديدة.",
        )

        val compiled = BookCompilerEngine.compileToMarkdown(
            bookTitle = "كتاب فاليث",
            authorName = "موري",
            chapters = listOf(note1, note2),
        )

        assertTrue(compiled.contains("# كتاب فاليث"))
        assertTrue(compiled.contains("> تأليف: موري"))
        assertTrue(compiled.contains("## فهرس الفصول"))
        assertTrue(compiled.contains("1. الفصل الأول: البداية"))
        assertTrue(compiled.contains("2. الفصل الثاني: الأفق"))
        assertTrue(compiled.contains("## الفصل 1: الفصل الأول: البداية"))
        assertTrue(compiled.contains("نص الفصل الأول في مخطوطة فاليث."))
        assertTrue(compiled.contains("## الفصل 2: الفصل الثاني: الأفق"))
        assertTrue(compiled.contains("نص الفصل الثاني مع تفاصيل جديدة."))
    }

    @Test
    fun graphPhysicsSolverStepsWithoutErrorOnJvm() {
        val notes = listOf(
            NoteItem(id = "n-1", title = "الفلك", content = "يرتبط مع [[الفيزياء]] #علوم"),
            NoteItem(id = "n-2", title = "الفيزياء", content = "يرتبط مع [[الرياضيات]] #علوم"),
            NoteItem(id = "n-3", title = "الرياضيات", content = "ملاحظة أساسية #علوم"),
        )
        val graph = MoriyumiKnowledgeEngine.buildGraph(notes)
        val nodes = GraphPhysicsSolver.createInitialLayout(graph.nodes)

        var energy = 0f
        repeat(20) {
            energy = GraphPhysicsSolver.step(nodes, graph.edges)
        }

        assertEquals(3, nodes.size)
        assertTrue("Expected finite energy", energy.isFinite())
        assertTrue("Expected finite coordinates", nodes.all { it.x.isFinite() && it.y.isFinite() })
    }

    @Test
    fun allSixBundledTtfFontsAreLoadableFromClasspath() {
        val expectedFonts = listOf(
            "ibm_plex_sans_arabic_regular.ttf",
            "ibm_plex_sans_arabic_medium.ttf",
            "ibm_plex_sans_arabic_semibold.ttf",
            "ibm_plex_sans_arabic_bold.ttf",
            "readex_pro_semibold.ttf",
            "readex_pro_bold.ttf",
        )

        expectedFonts.forEach { fileName ->
            val resourcePath = "/fonts/$fileName"
            val stream = javaClass.getResourceAsStream(resourcePath)
            assertNotNull("Expected bundled font resource at $resourcePath", stream)
            val bytes = stream!!.use { it.readBytes() }
            assertTrue("Expected non-empty TTF font at $resourcePath (got ${bytes.size} bytes)", bytes.size > 1024)
        }
    }
}
