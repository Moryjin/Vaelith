package com.moryjin.moriyumi.core.model

import kotlinx.serialization.Serializable

/**
 * VÆLITH 1.2 «NEON» — Waves W2–W6B Pure Multiplatform Models.
 * Shared across Android (`:app`) and Windows Desktop (`:desktop`) with zero platform dependencies.
 */

// ==================== WAVE W2: PAGE STUDIO, WATERMARKS, FONTS & RITUALS ====================

@Serializable
enum class PageFrameStyle(val labelAr: String, val labelEn: String) {
    NONE("بلا إطار", "None"),
    CLASSIC_LINE("إطار خطي كلاسيكي", "Classic Line"),
    DOUBLE_ROYAL("إطار ملكي مزدوج", "Royal Double"),
    CORNER_ORNAMENT("زوايا أدبية مزخرفة", "Editorial Corners"),
    NOTEBOOK_MARGIN("هامش دفتر مسطّر", "Notebook Margin"),
    PARCHMENT_BORDER("إطار مخطوطة عاجية", "Manuscript Border"),
}

@Serializable
data class PageWatermarkConfig(
    val enabled: Boolean = false,
    val text: String = "",
    val opacity: Float = 0.14f,
    val angleDeg: Float = -32f,
)

@Serializable
data class CustomFontRecord(
    val id: String,
    val displayName: String,
    val fileName: String,
    val format: String = "TTF",
    val sizeBytes: Long = 0L,
    val importedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class PdfExportOptions(
    val includeTitle: Boolean = true,
    val includeBody: Boolean = true,
    val includeChecklists: Boolean = true,
    val includeTags: Boolean = true,
    val includeMetadata: Boolean = true,
    val includeAttachmentsList: Boolean = false,
    val frameStyle: PageFrameStyle = PageFrameStyle.NONE,
    val watermark: PageWatermarkConfig = PageWatermarkConfig(),
)

// ==================== WAVE W3: UNIFIED BOOK HUB & WORLDBUILDING ====================

@Serializable
enum class BookChapterStatus(val labelAr: String, val colorHex: String) {
    DRAFT("مسودة", "#94A3B8"),
    REVISION("مراجعة", "#F59E0B"),
    POLISHED("منقّح", "#38BDF8"),
    FINAL("مكتمل", "#34D399"),
    ;

    fun next(): BookChapterStatus = entries[(ordinal + 1) % entries.size]
}

@Serializable
enum class BookTrimSize(
    val labelAr: String,
    val widthPt: Int,
    val heightPt: Int,
) {
    TRIM_5X8("5×8 إنش (رواية جيب)", 360, 576),
    TRIM_5_5X8_5("5.5×8.5 إنش (روائي قياسي)", 396, 612),
    TRIM_6X9("6×9 إنش (طباعة فاخرة)", 432, 648),
    TRIM_A5("A5 (طباعة عربية قياسية)", 420, 595),
    TRIM_A4("A4 (مخطوطة مراجعة)", 595, 842),
}

@Serializable
enum class BookDividerStyle(val labelAr: String, val glyph: String) {
    ORNAMENT_STARS("نجوم أدبية", "✦   ✦   ✦"),
    ORNAMENT_FLEURON("زخرفة كلاسيكية", "❦"),
    ORNAMENT_DIAMOND("معين هندسي", "◆   ❖   ◆"),
    ORNAMENT_LINE("خط فاصل ناعم", "──────────"),
    MINIMAL("نقاط هادئة", "•  •  •"),
}

@Serializable
data class BookTypesettingConfig(
    val trimSize: BookTrimSize = BookTrimSize.TRIM_6X9,
    val mirroredGutterMargins: Boolean = true,
    val includeTitlePage: Boolean = true,
    val includeCopyrightPage: Boolean = true,
    val copyrightYear: String = "2026",
    val dedicationText: String = "",
    val includeTableOfContents: Boolean = true,
    val aboutAuthorText: String = "",
    val runningHeaderEnabled: Boolean = true,
    val dropCapEnabled: Boolean = true,
    val dividerStyle: BookDividerStyle = BookDividerStyle.ORNAMENT_STARS,
    val bodyFontSizePt: Float = 11.5f,
)

@Serializable
data class BookChapterRef(
    val noteId: String,
    val title: String,
    val orderIndex: Int,
    val partTitle: String = "",
    val wordCount: Int = 0,
    // Scrivener-style Corkboard metadata
    val synopsis: String = "",
    val povCharacter: String = "",
    val status: BookChapterStatus = BookChapterStatus.DRAFT,
    val cardColorHex: String = "#9675FF",
)

@Serializable
data class BookProjectRecord(
    val id: String,
    val title: String,
    val author: String = "",
    val subtitle: String = "",
    val languageTag: String = "ar",
    val coverColorHex: String = "#6E48DB",
    val targetWordCount: Int = 50_000,
    val chapters: List<BookChapterRef> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis(),
    // World Anvil series sharing + Ulysses deadline pacer + Atticus typesetting
    val seriesName: String = "",
    val folderId: String? = null,
    val deadlineEpochDay: Long? = null,
    val restWeekdays: List<Int> = emptyList(), // Calendar.DAY_OF_WEEK (1=Sun..7=Sat)
    val typesetting: BookTypesettingConfig = BookTypesettingConfig(),
)

@Serializable
enum class StoryEntityKind(val labelAr: String) {
    CHARACTER("شخصية"),
    LOCATION("مكان"),
    FACTION("فصيل / مملكة"),
    ARTIFACT("أداة / رمز"),
    LORE("قانون / أسطورة"),
}

@Serializable
data class StoryBibleEntity(
    val id: String,
    val bookId: String,
    val name: String,
    val kind: StoryEntityKind = StoryEntityKind.CHARACTER,
    val summary: String = "",
    val traits: List<String> = emptyList(),
    val colorHex: String = "#9675FF",
    // Aeon Timeline auto-age & World Anvil series sharing
    val seriesScope: Boolean = false,
    val birthYear: Int? = null,
    val deathYear: Int? = null,
    val eraName: String = "",
    val linkedNoteId: String? = null,
)

@Serializable
data class CharacterRelationEdge(
    val id: String,
    val bookId: String,
    val fromEntityId: String,
    val toEntityId: String,
    val relationLabel: String,
    val colorHex: String = "#C4B5FD",
)

@Serializable
data class StoryMapPin(
    val id: String,
    val bookId: String,
    val label: String,
    val normX: Float, // 0f..1f on map image
    val normY: Float, // 0f..1f on map image
    val linkedNoteId: String? = null,
    val colorHex: String = "#D9BC82",
)

@Serializable
data class StoryTimelineEvent(
    val id: String,
    val bookId: String,
    val eraLabel: String,
    val title: String,
    val description: String = "",
    val orderIndex: Int = 0,
    // Aeon Timeline dual chronological vs narrative order + linked characters
    val chronologicalYear: Int? = null,
    val chronologicalMonth: Int = 1,
    val narrativeChapterIndex: Int? = null,
    val linkedChapterNoteId: String? = null,
    val linkedCharacterIds: List<String> = emptyList(),
    val seriesScope: Boolean = false,
)

@Serializable
data class EditorialReviewComment(
    val id: String,
    val author: String = "",
    val dateIso: String = "",
    val quotedSnippet: String = "",
    val commentText: String,
    val resolved: Boolean = false,
    val chapterNoteId: String? = null,
)

@Serializable
data class AuthorStudioWorkspace(
    val books: List<BookProjectRecord> = emptyList(),
    val entities: List<StoryBibleEntity> = emptyList(),
    val relations: List<CharacterRelationEdge> = emptyList(),
    val timelineEvents: List<StoryTimelineEvent> = emptyList(),
    val mapPins: List<StoryMapPin> = emptyList(),
    val reviewCommentsByBookId: Map<String, List<EditorialReviewComment>> = emptyMap(),
)

// ==================== WAVE W4–W5: SMART FOLDERS, UNDO JOURNAL & TRACKERS ====================

@Serializable
data class SmartFolderRule(
    val id: String,
    val name: String,
    val requiredTag: String? = null,
    val requiredColorHex: String? = null,
    val onlyPinned: Boolean = false,
    val onlyFavorites: Boolean = false,
    val onlyWithChecklists: Boolean = false,
    val onlyWithLinks: Boolean = false,
    val textQuery: String = "",
)

@Serializable
data class PersistentUndoEntry(
    val timestampMs: Long,
    val content: String,
    val summary: String = "",
)

@Serializable
data class ReadingBookTrackerItem(
    val id: String,
    val title: String,
    val author: String = "",
    val totalPages: Int = 200,
    val currentPage: Int = 0,
    val rating: Int = 0,
    val status: String = "READING", // PLANNED, READING, FINISHED
) {
    val progressRatio: Float
        get() = if (totalPages <= 0) 0f else (currentPage.toFloat() / totalPages.toFloat()).coerceIn(0f, 1f)
}

@Serializable
data class HabitTrackerItem(
    val id: String,
    val title: String,
    val emoji: String = "✨",
    val completedDateKeys: List<String> = emptyList(),
)

// ==================== WAVE W6A–W6B: DIRECT INK-ON-PDF, STUDY TAPE & IMAGE OCCLUSION ====================

@Serializable
data class NormalizedPoint(val x: Float, val y: Float, val pressure: Float = 0.5f)

@Serializable
data class PdfInkStroke(
    val id: String,
    val pageIndex: Int,
    val colorHex: String = "#6E48DB",
    val widthNorm: Float = 0.005f,
    val isHighlighter: Boolean = false,
    val timestampAudioMs: Long? = null,
    val points: List<NormalizedPoint> = emptyList(),
)

@Serializable
data class StudyMaskingTapeRect(
    val id: String,
    val pageIndex: Int,
    val leftNorm: Float,
    val topNorm: Float,
    val rightNorm: Float,
    val bottomNorm: Float,
    val label: String = "",
    val isRevealed: Boolean = false,
    val colorHex: String = "#6E48DB",
)

@Serializable
data class ImageOcclusionCard(
    val id: String,
    val imageUri: String,
    val promptTitle: String,
    val masks: List<StudyMaskingTapeRect> = emptyList(),
    val repetitions: Int = 0,
    val easeFactor: Float = 2.5f,
    val intervalDays: Int = 1,
    val nextReviewAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class AudioTimestampAnchor(
    val id: String,
    val noteId: String,
    val audioUri: String,
    val positionMs: Long,
    val paragraphTag: String,
)
