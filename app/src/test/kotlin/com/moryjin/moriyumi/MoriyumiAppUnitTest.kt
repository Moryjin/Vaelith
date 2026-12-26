package com.moryjin.moriyumi

import com.moryjin.moriyumi.core.model.MORIYUMI_STICKERS_POOL
import com.moryjin.moriyumi.core.model.StickerRarity
import com.moryjin.moriyumi.core.model.countWords
import com.moryjin.moriyumi.core.model.formatTimeSpent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoriyumiAppUnitTest {
    @Test
    fun wordCountingAndTimeFormattingWorkForArabicAndEnglish() {
        assertEquals(4, countWords("مرحباً بك في موريومي"))
        assertEquals(0, countWords("   "))
        assertEquals("45ث", formatTimeSpent(45L))
        assertEquals("2د 5ث", formatTimeSpent(125L))
        assertEquals("1س 5د", formatTimeSpent(3900L))
    }

    @Test
    fun stickersPoolContainsAllFiveRaritiesWith200UniqueIds() {
        assertEquals(200, MORIYUMI_STICKERS_POOL.size)
        assertEquals(200, MORIYUMI_STICKERS_POOL.map { it.id }.toSet().size)
        assertEquals(5, StickerRarity.entries.size)
        StickerRarity.entries.forEach { rarity ->
            assertTrue(MORIYUMI_STICKERS_POOL.any { it.rarity == rarity })
        }
        val txt = MoriyumiNoteTools.exportPlainText("عنوان", "## مرحباً **موريومي** [[رابط]]")
        assertTrue(txt.contains("مرحباً موريومي رابط"))
    }

    @Test
    fun achievementSoundSynthesizerProducesValidNonSilentPcmWithoutClipping() {
        val pcm = com.moryjin.moriyumi.media.AchievementSoundPlayer.synthesizePcm16(
            listOf(
                com.moryjin.moriyumi.media.AchievementSoundPlayer.ChimeNote(523.25, 0.0, 0.3, 0.58),
                com.moryjin.moriyumi.media.AchievementSoundPlayer.ChimeNote(783.99, 0.1, 0.35, 0.68),
            ),
        )
        assertTrue(pcm.size > 15_000)
        assertTrue(pcm.any { kotlin.math.abs(it.toInt()) > 8_000 })
        // Tail fade-out reaches near zero so no audio click occurs
        assertTrue(kotlin.math.abs(pcm.last().toInt()) < 200)
        // Stereo expansion preserves both channels and appends exact trailing silence frames
        val stereo = com.moryjin.moriyumi.media.AchievementSoundPlayer.toStereoWithTailSilence(pcm, 1_000)
        assertEquals((pcm.size + 1_000) * 2, stereo.size)
        assertEquals(pcm[1_000], stereo[2_000])
        assertEquals(pcm[1_000], stereo[2_001])
        assertEquals(0.toShort(), stereo.last())
        // Fresh installs should enable achievement sound & celebrations by default
        assertEquals(false, com.moryjin.moriyumi.core.model.MoriyumiSettings().quietAchievements)
    }

    @Test
    fun interactiveChecklistParserAndTogglePreserveSurroundingText() {
        val raw = "# خطة اليوم\n- [ ] مراجعة الفصل الأول\n- [x] حفظ نسخة احتياطية\nسطر عادي"
        val items = MoriyumiNoteTools.parseChecklistItems(raw)
        assertEquals(2, items.size)
        assertEquals(false, items[0].checked)
        assertEquals("مراجعة الفصل الأول", items[0].label)
        assertEquals(true, items[1].checked)

        val toggled = MoriyumiNoteTools.toggleChecklistItem(raw, items[0].lineIndex)
        val after = MoriyumiNoteTools.parseChecklistItems(toggled)
        assertEquals(true, after[0].checked)
        assertTrue(toggled.contains("سطر عادي"))

        val md = MoriyumiNoteTools.exportMarkdown("خطة اليوم", toggled)
        assertTrue(md.startsWith("# خطة اليوم"))
    }

    @Test
    fun neonV12ReleaseMetadataMoriGlassAndTreeVisualStylesAreConsistent() {
        assertEquals("VÆLITH", com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.BRAND_NAME)
        assertEquals(BuildConfig.VERSION_NAME, com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.VERSION_NAME)
        assertEquals(BuildConfig.VERSION_CODE, com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.VERSION_CODE)
        assertEquals("نيون", com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.CODENAME_AR)
        assertEquals("Neon", com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.CODENAME_EN)
        assertTrue(com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.DEVELOPER_AR.contains("عبدالعظيم الشريقي"))
        assertTrue(com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.DEVELOPER_EN.contains("Abdelazim Al-Shuraiki"))
        assertTrue(com.moryjin.moriyumi.core.model.MoriyumiThemeMode.entries.contains(com.moryjin.moriyumi.core.model.MoriyumiThemeMode.MORI_GLASS))
        assertEquals(5, com.moryjin.moriyumi.core.model.IdeaTreeVisualStyle.entries.size)
        assertTrue(com.moryjin.moriyumi.core.model.IdeaTreeVisualStyle.entries.contains(com.moryjin.moriyumi.core.model.IdeaTreeVisualStyle.SKILL_TREE_RPG))
        assertEquals(
            com.moryjin.moriyumi.core.model.IdeaTreeVisualStyle.SKILL_TREE_RPG,
            com.moryjin.moriyumi.core.model.IdeaTreeVisualStyle.fromStored("invalid_style"),
        )
    }
}
