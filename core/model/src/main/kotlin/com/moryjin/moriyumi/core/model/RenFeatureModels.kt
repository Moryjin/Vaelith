package com.moryjin.moriyumi.core.model

import kotlinx.serialization.Serializable

/**
 * Moriyumi v7.0.0 «رين» (Ren) — ColorNote, Jnotes, Flashcards (SM-2),
 * Kanban, Mood, Time Capsule, and Quote Card core models.
 */
@Serializable
enum class NoteKind(val labelAr: String) {
    TEXT("ملاحظة نصية"),
    CHECKLIST("قائمة مهام"),
    INK_NOTEBOOK("دفتر حبر"),
}

@Serializable
enum class KanbanStatus(val labelAr: String, val badgeEmoji: String) {
    IDEA("أفكار", "💡"),
    IN_PROGRESS("قيد العمل", "⚡"),
    DONE("مكتمل", "✅"),
}

@Serializable
enum class ReminderRepeat(val labelAr: String) {
    NONE("مرة واحدة"),
    DAILY("يومياً"),
    WEEKLY("أسبوعياً"),
}

@Serializable
data class NoteColorOption(
    val id: String,
    val labelAr: String,
    val hex: String?,
)

object NoteColorPalette {
    val ALL: List<NoteColorOption> = listOf(
        NoteColorOption("default", "افتراضي", null),
        NoteColorOption("sky", "زجاج سماوي", "#38BDF8"),
        NoteColorOption("amber", "عنبر ذهبي", "#F5C469"),
        NoteColorOption("mint", "زمرد هادئ", "#34D399"),
        NoteColorOption("violet", "بنفسجي ناعم", "#A78BFA"),
        NoteColorOption("rose", "وردي شفق", "#FB7185"),
        NoteColorOption("coral", "مرجاني دافئ", "#FB923C"),
        NoteColorOption("teal", "تركواز عميق", "#2DD4BF"),
        NoteColorOption("indigo", "نيلي ليلي", "#818CF8"),
    )

    val MOODS: List<Pair<String, String>> = listOf(
        "😌" to "هادئ",
        "🔥" to "متحمّس",
        "💡" to "مُلهَم",
        "✨" to "ممتن",
        "🎯" to "مركّز",
        "🌧️" to "متعب",
    )
}

@Serializable
data class ChecklistItem(
    val id: String,
    val text: String,
    val isDone: Boolean = false,
    val sortOrder: Int = 0,
)

@Serializable
enum class PaperTemplate(val labelAr: String) {
    BLANK("ورق فارغ"),
    RULED("مسطّر"),
    GRID("مربعات"),
    DOT_GRID("نقطي"),
    CORNELL("كورنيل"),
}

@Serializable
enum class InkToolType(val labelAr: String) {
    FOUNTAIN_PEN("قلم حبر"),
    BALLPOINT("قلم جاف"),
    HIGHLIGHTER("هايلايتر"),
    ERASER("ممحاة"),
    STUDY_TAPE("شريط المذاكرة"),
    LASER_POINTER("مؤشر الليزر"),
}

@Serializable
data class PenPreset(
    val id: String,
    val labelAr: String,
    val tool: InkToolType,
    val colorHex: String,
    val widthNorm: Float = 0.0055f,
    val alpha: Float = 1f,
)

object DefaultPenCase {
    val PRESETS: List<PenPreset> = listOf(
        PenPreset("pen_cyan", "حبر سماوي", InkToolType.FOUNTAIN_PEN, "#7BE3FF", 0.0055f, 1f),
        PenPreset("pen_ink", "حبر داكن", InkToolType.BALLPOINT, "#F1F5F9", 0.0045f, 1f),
        PenPreset("pen_gold", "قلم ذهبي", InkToolType.FOUNTAIN_PEN, "#F5C469", 0.006f, 1f),
        PenPreset("pen_rose", "قلم أحمر", InkToolType.BALLPOINT, "#FB7185", 0.005f, 1f),
        PenPreset("hl_amber", "هايلايتر ذهبي", InkToolType.HIGHLIGHTER, "#FACC15", 0.026f, 0.36f),
        PenPreset("hl_mint", "هايلايتر نعناع", InkToolType.HIGHLIGHTER, "#34D399", 0.026f, 0.34f),
    )
}

/**
 * Normalized (0f..1f) ink coordinate so strokes stay pixel-aligned across phone,
 * tablet, and exported PDF pages regardless of screen DPI or aspect ratio.
 */
@Serializable
data class InkPoint(
    val x: Float,
    val y: Float,
    val pressure: Float = 1f,
)

@Serializable
data class InkStroke(
    val id: String,
    val tool: InkToolType = InkToolType.FOUNTAIN_PEN,
    val colorHex: String = "#7BE3FF",
    val widthNorm: Float = 0.0055f,
    val alpha: Float = 1f,
    val points: List<InkPoint> = emptyList(),
)

/**
 * Jnotes-style Study Tape: hides an answer/formula on the page; tap to peel/reveal
 * for active recall studying and tap again to cover.
 */
@Serializable
data class StudyTapeStrip(
    val id: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val colorHex: String = "#F5C469",
    val isRevealed: Boolean = false,
)

@Serializable
data class InkPage(
    val pageIndex: Int,
    val strokes: List<InkStroke> = emptyList(),
    val studyTapes: List<StudyTapeStrip> = emptyList(),
)

@Serializable
data class InkNotebook(
    val id: String,
    val title: String,
    val linkedNoteId: String? = null,
    val sourcePdfUri: String? = null,
    val paperTemplate: PaperTemplate = PaperTemplate.RULED,
    val coverColorHex: String = "#38BDF8",
    val pages: List<InkPage> = listOf(InkPage(0)),
    val penPresets: List<PenPreset> = DefaultPenCase.PRESETS,
    val lastPageIndex: Int = 0,
    val bookmarkedPages: List<Int> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
enum class FlashcardGrade(val labelAr: String, val quality: Int) {
    AGAIN("أعدها", 1),
    HARD("صعب", 3),
    GOOD("جيد", 4),
    EASY("سهل", 5),
}

@Serializable
data class FlashcardItem(
    val id: String,
    val noteId: String,
    val front: String,
    val back: String,
    val repetitions: Int = 0,
    val intervalDays: Int = 0,
    val easeFactor: Double = 2.5,
    val nextReviewAtMs: Long = System.currentTimeMillis(),
    val lastReviewedAtMs: Long? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Serializable
enum class QuoteCardStyle(val labelAr: String, val bgTopHex: String, val bgBottomHex: String, val accentHex: String, val textHex: String) {
    MORI_GLASS("زجاج VÆLITH", "#081426", "#0D2440", "#7BE3FF", "#F8FAFC"),
    AMBER_ATELIER("حبر العنبر", "#120F0B", "#261B0D", "#F5C469", "#FEF3C7"),
    EMERALD_NIGHT("ليل الزمرد", "#061914", "#0C2F26", "#66E6B0", "#ECFDF5"),
    PAPER_STUDIO("ورق الاستوديو", "#F8F5EE", "#EDE6D8", "#B57414", "#1F2937"),
}

@Serializable
data class TocHeading(
    val level: Int,
    val title: String,
    val lineIndex: Int,
    val charOffset: Int,
)

@Serializable
data class AudioTimestampMarker(
    val rawTag: String,
    val seconds: Int,
    val startIndex: Int,
)
