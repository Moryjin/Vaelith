package com.moryjin.moriyumi.core.model

import kotlinx.serialization.Serializable

/**
 * VÆLITH 1.2.0 «نيون» (Neon) — Official Release Registry & Brand Constants.
 * Formerly known as Moriyumi (v1–v7); maintains full in-place upgrade compatibility.
 */
object MoriyumiReleaseInfo {
    const val BRAND_NAME: String = "VÆLITH"
    const val BRAND_ASCII: String = "Vaelith"
    const val BRAND_AR: String = "فاليث"
    const val TAGLINE_EN: String = "Beyond the Ordinary."
    const val TAGLINE_AR: String = "ما وراء المألوف"
    const val LEGACY_NAME: String = "Moriyumi"
    const val VERSION_NAME: String = "1.2.0"
    const val VERSION_CODE: Int = 80004
    const val CODENAME_AR: String = "نيون"
    const val CODENAME_EN: String = "Neon"
    const val DISPLAY_TAG_AR: String = "VÆLITH v1.2.0 «نيون»"
    const val DISPLAY_TAG_FULL: String = "VÆLITH 1.2.0 — نيون (Neon)"
    const val DEVELOPER_AR: String = "عبدالعظيم الشريقي / موري"
    const val DEVELOPER_EN: String = "Abdelazim Al-Shuraiki / Mory"
    val IDEA_CONTRIBUTORS_AR: List<String> = listOf(
        "بارنيس",
        "علي السعداوي",
        "حسن الوحيشي",
        "سفيان اكنير",
        "مروان ابلول",
        "morax21hp",
        "رانيا طلحان",
        "زياد مفرح",
        "ريان فلكي",
    )
    val IDEA_CONTRIBUTORS_EN: List<String> = listOf(
        "Barnes",
        "Ali Al-Saadawi",
        "Hassan Al-Wahishi",
        "Sufyan Aknir",
        "Marwan Abloul",
        "morax21hp",
        "Rania Talhan",
        "Ziyad Mufarreh",
        "Rayan Falaki",
    )
}

@Serializable
enum class WorkspaceProfile(val labelAr: String, val subtitleAr: String) {
    MINIMAL("بسيط", "واجهة هادئة للتركيز على الكتابة فقط"),
    NOVELIST("كاتب", "أدوات الفصول والروايات والشعر وتصدير الكتب"),
    STUDENT("طالب", "مذاكرة المستندات ودفاتر الحبر وبطاقات المراجعة"),
    FULL_STUDIO("كامل", "جميع أدوات ومساحات فاليث مفتوحة"),
    ;

    companion object {
        fun fromStored(raw: String?): WorkspaceProfile =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: FULL_STUDIO
    }
}

@Serializable
enum class VaelithMotionPreset(val labelAr: String) {
    FULL("كامل"),
    REDUCED("خفيف"),
    OFF("مغلق"),
    ;

    companion object {
        fun fromStored(raw: String?): VaelithMotionPreset =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: FULL
    }
}

@Serializable
enum class VaelithHapticsPreset(val labelAr: String) {
    SOFT("ناعم"),
    CRISP("قوي"),
    OFF("مغلق"),
    ;

    companion object {
        fun fromStored(raw: String?): VaelithHapticsPreset =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: SOFT
    }
}

@Serializable
enum class SolarSpeedPreset(val label: String, val multiplier: Float) {
    CINEMATIC_SLOW("0.15x", 0.15f),
    GENTLE("0.3x", 0.30f),
    CALM("0.5x", 0.50f),
    NORMAL("1x", 1.0f),
    FAST("3x", 3.0f),
    HYPER("8x", 8.0f),
}

@Serializable
enum class MoriyumiThemeMode(val labelAr: String, val subtitleAr: String) {
    MORI_GLASS("زجاج VÆLITH", "أوبسيديان زجاجي بحواف بلاتينية ووميض بنفسجي ملكي"),
    DARK("أوبسيديان VÆLITH", "الأسود الأوبسيدياني الكلاسيكي مع الفضة والعاج"),
    OBSIDIAN_VIOLET("أزرق منتصف الليل", "عمق سماوي ليلي هادئ للكتابة والتركيز الطويل"),
    LIGHT("عاج VÆLITH", "عاج دافئ عالي التباين للقراءة والكتابة النهارية"),
    OFFICE_WORD("مستند كلاسيكي", "واجهة مكتبية كلاسيكية بأزرق ملكي وورقة بيضاء مريحة للكتابة"),
    AMOLED("فراغ OLED", "أسود عميق موفّر للطاقة لشاشات OLED"),
}

@Serializable
enum class WritingPaperTint(
    val labelAr: String,
    val bgHex: String,
    val textHex: String,
    val isDark: Boolean,
) {
    THEME_DEFAULT("افتراضي الثيم", "", "", false),
    BOOK_CREAM("ورق كتاب كريمي", "#FBF8F1", "#1F1D19", false),
    WARM_IVORY("ورق عاجي دافئ", "#F6EFE2", "#26211A", false),
    EYE_CARE_SAGE("أخضر مريح للعين", "#E8F1E8", "#1A261E", false),
    CLASSIC_WHITE("ورق أبيض كلاسيكي", "#FFFFFF", "#1B1A19", false),
    SOFT_OBSIDIAN("ليل أوبسيديان هادئ", "#14151E", "#E6E3DC", true),
    MIDNIGHT_INK("حبر منتصف الليل", "#0F1724", "#DCE6F2", true),
    ;

    companion object {
        fun fromStored(raw: String?): WritingPaperTint =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: THEME_DEFAULT
    }
}

@Serializable
enum class CounterUnitMode(val labelAr: String) {
    WORDS("الكلمات فقط"),
    CHARACTERS("الحروف فقط"),
    BOTH("الكلمات والحروف معاً"),
    ;

    companion object {
        fun fromStored(raw: String?): CounterUnitMode =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: BOTH
    }
}

@Serializable
enum class WritingLineSpacing(val labelAr: String, val multiplier: Float) {
    COMPACT("مضغوط (1.35x)", 1.35f),
    COMFORTABLE("مريح للعين (1.65x)", 1.65f),
    NOVEL("روائي واسع (1.95x)", 1.95f),
    ;

    companion object {
        fun fromStored(raw: String?): WritingLineSpacing =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: COMFORTABLE
    }
}

@Serializable
enum class WritingTextAlign(val labelAr: String) {
    RIGHT("يمين"),
    CENTER("وسط"),
    LEFT("يسار"),
    JUSTIFY("ضبط الحواف"),
    START("تلقائي"),
    ;

    companion object {
        fun fromStored(raw: String?): WritingTextAlign =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: START
    }
}

@Serializable
enum class WritingFontFamily(val labelAr: String) {
    SANS("خط عصري نظيف"),
    SERIF("خط أدبي روائي"),
    MONO("خط أحادي برمجي"),
    ;

    companion object {
        fun fromStored(raw: String?): WritingFontFamily =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: SANS
    }
}

@Serializable
enum class AttachmentType {
    IMAGE,
    AUDIO,
    PDF,
    DOCX,
    MARKDOWN,
}

@Serializable
data class NoteAttachment(
    val id: String,
    val type: AttachmentType,
    val name: String,
    val uri: String,
    val sizeBytes: Long = 0L,
    val durationSec: Int = 0,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class NoteItem(
    val id: String,
    val title: String,
    val content: String,
    val folderId: String? = null,
    val tagIds: List<String> = emptyList(),
    val isFavorite: Boolean = false,
    val isPinned: Boolean = false,
    val isTrashed: Boolean = false,
    val trashedAtMs: Long? = null,
    val timeSpentSec: Long = 0L,
    val attachments: List<NoteAttachment> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val treeId: String? = null,
    val parentNoteId: String? = null,
    val treeWordGoal: Int = 500,
    val treeVisualStyle: String = IdeaTreeVisualStyle.SKILL_TREE_RPG.name,
    val treeNodeSlot: Int = -1,
    val treeNodePosX: Float? = null,
    val treeNodePosY: Float? = null,
    val treeNodeImageUri: String? = null,
    // v7.0 «رين» (Ren) — ColorNote, Checklists, Calendar, Reminders, Mood, Kanban, Solar/Earth, Secret Lock, Time Capsule, PDF Link
    val colorHex: String? = null,
    val noteKind: NoteKind = NoteKind.TEXT,
    val checklistItems: List<ChecklistItem> = emptyList(),
    val moodEmoji: String? = null,
    val kanbanStatus: KanbanStatus = KanbanStatus.IDEA,
    val reminderAtMs: Long? = null,
    val reminderRepeat: ReminderRepeat = ReminderRepeat.NONE,
    val isStatusBarPinned: Boolean = false,
    val calendarDateKey: String? = null,
    val planetId: String = DefaultSolarSystem.EARTH_ID,
    val moonId: String? = null,
    val countryCode: String? = null,
    val geoLat: Float? = null,
    val geoLon: Float? = null,
    val isSecretLocked: Boolean = false,
    val timeCapsuleUnlockAtMs: Long? = null,
    val sourcePdfUri: String? = null,
    val sourcePdfPage: Int? = null,
    val isLockedContentUnavailable: Boolean = false,
) {
    val wordCount: Int
        get() = if (isLockedContentUnavailable) 0 else countWords("$title $content")

    val readingTimeMinutes: Int
        get() = if (isLockedContentUnavailable) 1 else estimateReadingTimeMinutes("$title $content")
}

/**
 * Lightweight vault list projection so opening a vault with many notes
 * stays responsive and avoids loading full note bodies into list memory.
 */
data class NoteSummary(
    val id: String,
    val title: String,
    val excerpt: String,
    val cachedWordCount: Int,
    val charCount: Int,
    val folderId: String?,
    val isFavorite: Boolean,
    val isPinned: Boolean,
    val timeSpentSec: Long,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val treeId: String? = null,
    val parentNoteId: String? = null,
    val treeNodeImageUri: String? = null,
    val colorHex: String? = null,
    val noteKind: NoteKind = NoteKind.TEXT,
    val moodEmoji: String? = null,
    val kanbanStatus: KanbanStatus = KanbanStatus.IDEA,
    val reminderAtMs: Long? = null,
    val isStatusBarPinned: Boolean = false,
    val calendarDateKey: String? = null,
    val planetId: String = DefaultSolarSystem.EARTH_ID,
    val moonId: String? = null,
    val countryCode: String? = null,
    val isSecretLocked: Boolean = false,
    val timeCapsuleUnlockAtMs: Long? = null,
    val cachedLinkCount: Int = 0,
    val cachedInlineTags: List<String> = emptyList(),
    val cachedChecklistDone: Int = 0,
    val cachedChecklistTotal: Int = 0,
    val tagIds: List<String> = emptyList(),
) {
    val displayTitle: String
        get() = if (isSecretLocked) tr("🔒 ملاحظة سرّية") else deriveDisplayTitle(title, excerpt)
}

@Serializable
data class NoteSnapshot(
    val id: String,
    val noteId: String,
    val title: String,
    val content: String,
    val savedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class FolderItem(
    val id: String,
    val name: String,
    val colorHex: String = "#F2B84B",
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class TagItem(
    val id: String,
    val name: String,
    val colorHex: String = "#5CD6C0",
)

@Serializable
enum class StickerRarity(val labelAr: String, val colorHex: String, val xpBonus: Int) {
    COMMON("شائع", "#8EA0B5", 10),
    RARE("نادر", "#5CD6C0", 25),
    EPIC("ملحمي", "#A882FF", 50),
    LEGENDARY("أسطوري", "#F2B84B", 100),
    MYTHIC("خرافي", "#FF6BD6", 250),
}

@Serializable
enum class StickerCollection(val labelAr: String) {
    ATELIER("المرسم"),
    COSMOS("النجوم"),
    NATURE("الطبيعة"),
    WISDOM("الحكمة"),
    CALM("الهدوء"),
    VOYAGE("الرحلة"),
    CRAFT("الفن"),
    BRAIN("العقل الثاني"),
    IMAGINATION("الخيال"),
    LEGENDS("الأساطير"),
}

@Serializable
data class StickerDef(
    val id: String,
    val nameAr: String,
    val badgeCode: String,
    val rarity: StickerRarity,
    val collection: StickerCollection = StickerCollection.ATELIER,
)

/**
 * Moriyumi v4.0 Complete 100-Sticker Collectible Catalog across 5 Rarity Tiers
 * (35 Common + 28 Rare + 20 Epic + 12 Legendary + 5 Mythic = 100 unique stickers).
 * Preserves st_01..st_25 IDs 100% intact for backward compatibility with existing users.
 */
val MORIYUMI_STICKERS_POOL: List<StickerDef> = listOf(
    // ===== COMMON (35) =====
    StickerDef("st_01", "بداية مشرقة", "SUN", StickerRarity.COMMON, StickerCollection.ATELIER),
    StickerDef("st_02", "خطوة أولى", "STEP", StickerRarity.COMMON, StickerCollection.VOYAGE),
    StickerDef("st_03", "قلب دافئ", "HEART", StickerRarity.COMMON, StickerCollection.CALM),
    StickerDef("st_04", "نجمة الفكرة", "STAR", StickerRarity.COMMON, StickerCollection.COSMOS),
    StickerDef("st_05", "شرارة الحماس", "SPARK", StickerRarity.COMMON, StickerCollection.IMAGINATION),
    StickerDef("st_06", "إلهام يومي", "IDEA", StickerRarity.COMMON, StickerCollection.BRAIN),
    StickerDef("st_07", "هدوء الفكر", "CALM", StickerRarity.COMMON, StickerCollection.CALM),
    StickerDef("st_08", "تأمل عميق", "MIND", StickerRarity.COMMON, StickerCollection.WISDOM),
    StickerDef("st_09", "إنجاز جميل", "DONE", StickerRarity.COMMON, StickerCollection.ATELIER),
    StickerDef("st_10", "دفتر المعرفة", "BOOK", StickerRarity.COMMON, StickerCollection.WISDOM),
    StickerDef("st_26", "فنجان قهوة", "CAFE", StickerRarity.COMMON, StickerCollection.CALM),
    StickerDef("st_27", "قلم حبر", "PEN", StickerRarity.COMMON, StickerCollection.ATELIER),
    StickerDef("st_28", "ورقة بيضاء", "PAGE", StickerRarity.COMMON, StickerCollection.ATELIER),
    StickerDef("st_29", "نسمة فجر", "DAWN", StickerRarity.COMMON, StickerCollection.NATURE),
    StickerDef("st_30", "غصن زيتون", "LEAF", StickerRarity.COMMON, StickerCollection.NATURE),
    StickerDef("st_31", "قطرة مطر", "RAIN", StickerRarity.COMMON, StickerCollection.NATURE),
    StickerDef("st_32", "سحابة هادئة", "CLOUD", StickerRarity.COMMON, StickerCollection.NATURE),
    StickerDef("st_33", "زهرة ياسمين", "BLOOM", StickerRarity.COMMON, StickerCollection.NATURE),
    StickerDef("st_34", "شمعة دافئة", "WAX", StickerRarity.COMMON, StickerCollection.CALM),
    StickerDef("st_35", "كوب شاي", "TEA", StickerRarity.COMMON, StickerCollection.CALM),
    StickerDef("st_36", "سطر أول", "LINE", StickerRarity.COMMON, StickerCollection.ATELIER),
    StickerDef("st_37", "مفتاح صغير", "KEY", StickerRarity.COMMON, StickerCollection.BRAIN),
    StickerDef("st_38", "مشبك ورق", "CLIP", StickerRarity.COMMON, StickerCollection.BRAIN),
    StickerDef("st_39", "وسم منظّم", "TAG", StickerRarity.COMMON, StickerCollection.BRAIN),
    StickerDef("st_40", "خريطة طريق", "MAP", StickerRarity.COMMON, StickerCollection.VOYAGE),
    StickerDef("st_41", "حقيبة رحالة", "PACK", StickerRarity.COMMON, StickerCollection.VOYAGE),
    StickerDef("st_42", "إشارة مرجعية", "MARK", StickerRarity.COMMON, StickerCollection.WISDOM),
    StickerDef("st_43", "حبر أسود", "INK", StickerRarity.COMMON, StickerCollection.CRAFT),
    StickerDef("st_44", "فرشاة رسم", "BRUSH", StickerRarity.COMMON, StickerCollection.CRAFT),
    StickerDef("st_45", "مكعب فكرة", "CUBE", StickerRarity.COMMON, StickerCollection.CRAFT),
    StickerDef("st_46", "نغمة هادئة", "NOTE", StickerRarity.COMMON, StickerCollection.CALM),
    StickerDef("st_47", "همسة ليل", "DUSK", StickerRarity.COMMON, StickerCollection.COSMOS),
    StickerDef("st_48", "شعاع صباح", "RAY", StickerRarity.COMMON, StickerCollection.COSMOS),
    StickerDef("st_49", "نافذة أمل", "VIEW", StickerRarity.COMMON, StickerCollection.IMAGINATION),
    StickerDef("st_50", "رسالة ودّ", "MAIL", StickerRarity.COMMON, StickerCollection.ATELIER),

    // ===== RARE (28) =====
    StickerDef("st_11", "عبقري التدوين", "IQ", StickerRarity.RARE, StickerCollection.BRAIN),
    StickerDef("st_12", "انطلاقة صاروخية", "JET", StickerRarity.RARE, StickerCollection.VOYAGE),
    StickerDef("st_13", "جوهرة الفكرة", "GEM", StickerRarity.RARE, StickerCollection.CRAFT),
    StickerDef("st_14", "تاج التركيز", "CROWN", StickerRarity.RARE, StickerCollection.WISDOM),
    StickerDef("st_15", "كأس المثابرة", "CUP", StickerRarity.RARE, StickerCollection.ATELIER),
    StickerDef("st_16", "حكيم الكلمات", "SAGE", StickerRarity.RARE, StickerCollection.WISDOM),
    StickerDef("st_17", "رائد الإبداع", "ART", StickerRarity.RARE, StickerCollection.CRAFT),
    StickerDef("st_51", "بوصلة المعرفة", "COMP", StickerRarity.RARE, StickerCollection.VOYAGE),
    StickerDef("st_52", "مصباح الأتيليه", "LAMP", StickerRarity.RARE, StickerCollection.ATELIER),
    StickerDef("st_53", "شبكة أفكار", "NODE", StickerRarity.RARE, StickerCollection.BRAIN),
    StickerDef("st_54", "رابط ذهبي", "LINK", StickerRarity.RARE, StickerCollection.BRAIN),
    StickerDef("st_55", "ساعة رملية", "TIME", StickerRarity.RARE, StickerCollection.CALM),
    StickerDef("st_56", "منظار النجوم", "LENS", StickerRarity.RARE, StickerCollection.COSMOS),
    StickerDef("st_57", "موجة إلهام", "WAVE", StickerRarity.RARE, StickerCollection.NATURE),
    StickerDef("st_58", "قمة الجبل", "PEAK", StickerRarity.RARE, StickerCollection.NATURE),
    StickerDef("st_59", "شلال الأفكار", "FALL", StickerRarity.RARE, StickerCollection.NATURE),
    StickerDef("st_60", "شجرة الحكمة", "OAK", StickerRarity.RARE, StickerCollection.NATURE),
    StickerDef("st_61", "ريشة ذهبية", "QUILL", StickerRarity.RARE, StickerCollection.ATELIER),
    StickerDef("st_62", "مخطوطة قديمة", "SCRL", StickerRarity.RARE, StickerCollection.WISDOM),
    StickerDef("st_63", "خزنة محصّنة", "SAFE", StickerRarity.RARE, StickerCollection.BRAIN),
    StickerDef("st_64", "طائرة ورقية", "KITE", StickerRarity.RARE, StickerCollection.IMAGINATION),
    StickerDef("st_65", "منطاد الأحلام", "AIR", StickerRarity.RARE, StickerCollection.VOYAGE),
    StickerDef("st_66", "مركب الورق", "SHIP", StickerRarity.RARE, StickerCollection.VOYAGE),
    StickerDef("st_67", "موشور الضوء", "PRISM", StickerRarity.RARE, StickerCollection.CRAFT),
    StickerDef("st_68", "منحوتة الرخام", "SCULP", StickerRarity.RARE, StickerCollection.CRAFT),
    StickerDef("st_69", "قوس قزح", "ARC", StickerRarity.RARE, StickerCollection.IMAGINATION),
    StickerDef("st_70", "فراشة الإلهام", "WING", StickerRarity.RARE, StickerCollection.IMAGINATION),
    StickerDef("st_71", "سكون الغابة", "PINE", StickerRarity.RARE, StickerCollection.CALM),

    // ===== EPIC (20) =====
    StickerDef("st_18", "عنقاء الإلهام", "PHX", StickerRarity.EPIC, StickerCollection.LEGENDS),
    StickerDef("st_19", "تنين الخيال", "DRG", StickerRarity.EPIC, StickerCollection.IMAGINATION),
    StickerDef("st_20", "شعلة الأتيليه", "FLM", StickerRarity.EPIC, StickerCollection.ATELIER),
    StickerDef("st_21", "هلال السكون", "MOON", StickerRarity.EPIC, StickerCollection.COSMOS),
    StickerDef("st_22", "نيزك العبقرية", "MTR", StickerRarity.EPIC, StickerCollection.COSMOS),
    StickerDef("st_72", "حجر أوبسيديان", "OBSD", StickerRarity.EPIC, StickerCollection.BRAIN),
    StickerDef("st_73", "سديم البنفسج", "NEBL", StickerRarity.EPIC, StickerCollection.COSMOS),
    StickerDef("st_74", "مرصد المعرفة", "DOME", StickerRarity.EPIC, StickerCollection.COSMOS),
    StickerDef("st_75", "مهندس الروابط", "ARCH", StickerRarity.EPIC, StickerCollection.BRAIN),
    StickerDef("st_76", "مكتبة الإسكندرية", "LIBR", StickerRarity.EPIC, StickerCollection.WISDOM),
    StickerDef("st_77", "ناسج الروايات", "WEAV", StickerRarity.EPIC, StickerCollection.IMAGINATION),
    StickerDef("st_78", "كيميائي الحبر", "ALCH", StickerRarity.EPIC, StickerCollection.CRAFT),
    StickerDef("st_79", "قصر الذاكرة", "MIND2", StickerRarity.EPIC, StickerCollection.BRAIN),
    StickerDef("st_80", "شفق القطب", "AURA", StickerRarity.EPIC, StickerCollection.NATURE),
    StickerDef("st_81", "بحر اللؤلؤ", "PEARL", StickerRarity.EPIC, StickerCollection.NATURE),
    StickerDef("st_82", "فارس القلم", "KNIT", StickerRarity.EPIC, StickerCollection.LEGENDS),
    StickerDef("st_83", "أوركسترا الصمت", "SYMP", StickerRarity.EPIC, StickerCollection.CALM),
    StickerDef("st_84", "بوصلة البحار", "NAVI", StickerRarity.EPIC, StickerCollection.VOYAGE),
    StickerDef("st_85", "ماسة الفكر", "DIAM", StickerRarity.EPIC, StickerCollection.CRAFT),
    StickerDef("st_86", "خاتم الحكماء", "RING", StickerRarity.EPIC, StickerCollection.WISDOM),

    // ===== LEGENDARY (12) =====
    StickerDef("st_23", "ملك الكتابة", "KING", StickerRarity.LEGENDARY, StickerCollection.LEGENDS),
    StickerDef("st_24", "سيد الكلمات", "LORD", StickerRarity.LEGENDARY, StickerCollection.LEGENDS),
    StickerDef("st_25", "أسطورة فاليث", "MYTH", StickerRarity.LEGENDARY, StickerCollection.LEGENDS),
    StickerDef("st_87", "مجرّة العقل الثاني", "GALX", StickerRarity.LEGENDARY, StickerCollection.COSMOS),
    StickerDef("st_88", "تاج الأوبسيديان", "APEX", StickerRarity.LEGENDARY, StickerCollection.BRAIN),
    StickerDef("st_89", "عميد المؤلفين", "AUTH", StickerRarity.LEGENDARY, StickerCollection.WISDOM),
    StickerDef("st_90", "شمس العنبر", "SOLR", StickerRarity.LEGENDARY, StickerCollection.ATELIER),
    StickerDef("st_91", "سفير الخيال", "ENVY", StickerRarity.LEGENDARY, StickerCollection.IMAGINATION),
    StickerDef("st_92", "حارس الخزنة العظمى", "GRDN", StickerRarity.LEGENDARY, StickerCollection.BRAIN),
    StickerDef("st_93", "سيد الملاحم", "EPIC", StickerRarity.LEGENDARY, StickerCollection.LEGENDS),
    StickerDef("st_94", "صانع العوالم", "WRLD", StickerRarity.LEGENDARY, StickerCollection.IMAGINATION),
    StickerDef("st_95", "نجم الشمال", "POLR", StickerRarity.LEGENDARY, StickerCollection.VOYAGE),

    // ===== MYTHIC (5 — Ultra Rare Tier!) =====
    StickerDef("st_96", "جوهرة الأزل", "ETRN", StickerRarity.MYTHIC, StickerCollection.LEGENDS),
    StickerDef("st_97", "روح فاليث", "SOUL", StickerRarity.MYTHIC, StickerCollection.ATELIER),
    StickerDef("st_98", "كون الأفكار اللامتناهي", "OMNI", StickerRarity.MYTHIC, StickerCollection.COSMOS),
    StickerDef("st_99", "إمبراطور المخطوطات", "EMPR", StickerRarity.MYTHIC, StickerCollection.WISDOM),
    StickerDef("st_100", "الختم الخرافي الكامل", "100X", StickerRarity.MYTHIC, StickerCollection.LEGENDS),

    // ===== BOTANICAL TREE COMPLETION REWARDS (v5.0 — 5 Exclusive Stickers) =====
    StickerDef("st_tree_01", "بذرة الإلهام الأولى", "SEED", StickerRarity.RARE, StickerCollection.NATURE),
    StickerDef("st_tree_02", "شتلة الفكر الحي", "SPROUT", StickerRarity.EPIC, StickerCollection.NATURE),
    StickerDef("st_tree_03", "شجرة المعرفة المورقة", "TREE", StickerRarity.LEGENDARY, StickerCollection.NATURE),
    StickerDef("st_tree_04", "إزهار الغابة الفضي", "BLSM", StickerRarity.LEGENDARY, StickerCollection.NATURE),
    StickerDef("st_tree_05", "شجرة فاليث الذهبية الأسطورية", "GOLDT", StickerRarity.MYTHIC, StickerCollection.LEGENDS),

    // ===== NEON 1.2 EXPANSION — COMMON (+30 -> 65 Common total) =====
    StickerDef("st_101", "فصل أول", "CH01", StickerRarity.COMMON, StickerCollection.ATELIER),
    StickerDef("st_102", "هامش ذكي", "MARG", StickerRarity.COMMON, StickerCollection.ATELIER),
    StickerDef("st_103", "مذكرة جيب", "PKT", StickerRarity.COMMON, StickerCollection.ATELIER),
    StickerDef("st_104", "قلم رصاص", "PENC", StickerRarity.COMMON, StickerCollection.CRAFT),
    StickerDef("st_105", "ممحاة نظيفة", "ERAS", StickerRarity.COMMON, StickerCollection.CRAFT),
    StickerDef("st_106", "مسطرة دقيقة", "RULE", StickerRarity.COMMON, StickerCollection.CRAFT),
    StickerDef("st_107", "ورقة مربعات", "GRID", StickerRarity.COMMON, StickerCollection.CRAFT),
    StickerDef("st_108", "دفتر مسطّر", "LINE2", StickerRarity.COMMON, StickerCollection.ATELIER),
    StickerDef("st_109", "نسيم المساء", "BREEZ", StickerRarity.COMMON, StickerCollection.NATURE),
    StickerDef("st_110", "أوراق الخريف", "AUTM", StickerRarity.COMMON, StickerCollection.NATURE),
    StickerDef("st_111", "ندى الصباح", "DEW", StickerRarity.COMMON, StickerCollection.NATURE),
    StickerDef("st_112", "حصاة النهر", "PEBL", StickerRarity.COMMON, StickerCollection.NATURE),
    StickerDef("st_113", "نار المدفأة", "HEAR", StickerRarity.COMMON, StickerCollection.CALM),
    StickerDef("st_114", "مطر النافذة", "DROP", StickerRarity.COMMON, StickerCollection.CALM),
    StickerDef("st_115", "صمت المكتبة", "SHHH", StickerRarity.COMMON, StickerCollection.CALM),
    StickerDef("st_116", "مصباح المكتب", "DESK", StickerRarity.COMMON, StickerCollection.CALM),
    StickerDef("st_117", "إشارة فكرة", "SIGN", StickerRarity.COMMON, StickerCollection.BRAIN),
    StickerDef("st_118", "بطاقة حفظ", "CARD", StickerRarity.COMMON, StickerCollection.BRAIN),
    StickerDef("st_119", "قائمة مهام", "TODO", StickerRarity.COMMON, StickerCollection.BRAIN),
    StickerDef("st_120", "ملخص سريع", "SUMM", StickerRarity.COMMON, StickerCollection.WISDOM),
    StickerDef("st_121", "اقتباس ملهم", "QUOT", StickerRarity.COMMON, StickerCollection.WISDOM),
    StickerDef("st_122", "فهرس منظم", "IDX", StickerRarity.COMMON, StickerCollection.WISDOM),
    StickerDef("st_123", "محطة عبور", "STOP", StickerRarity.COMMON, StickerCollection.VOYAGE),
    StickerDef("st_124", "تذكرة سفر", "TICK", StickerRarity.COMMON, StickerCollection.VOYAGE),
    StickerDef("st_125", "طريق هادئ", "PATH", StickerRarity.COMMON, StickerCollection.VOYAGE),
    StickerDef("st_126", "قمر صغير", "LUNR", StickerRarity.COMMON, StickerCollection.COSMOS),
    StickerDef("st_127", "شهاب عابر", "STRK", StickerRarity.COMMON, StickerCollection.COSMOS),
    StickerDef("st_128", "غيمة بنفسجية", "HAZE", StickerRarity.COMMON, StickerCollection.IMAGINATION),
    StickerDef("st_129", "حلم يقظة", "DRM", StickerRarity.COMMON, StickerCollection.IMAGINATION),
    StickerDef("st_130", "شعاع فجر", "GLOW", StickerRarity.COMMON, StickerCollection.IMAGINATION),

    // ===== NEON 1.2 EXPANSION — RARE (+26 -> 55 Rare total) =====
    StickerDef("st_131", "محبرّة كريستال", "INWK", StickerRarity.RARE, StickerCollection.ATELIER),
    StickerDef("st_132", "غلاف جلدي", "BIND", StickerRarity.RARE, StickerCollection.ATELIER),
    StickerDef("st_133", "مطبعة يدوية", "PRNT", StickerRarity.RARE, StickerCollection.CRAFT),
    StickerDef("st_134", "عدسة مكبّرة", "ZOOM", StickerRarity.RARE, StickerCollection.WISDOM),
    StickerDef("st_135", "خريطة الكنز", "TRSR", StickerRarity.RARE, StickerCollection.VOYAGE),
    StickerDef("st_136", "منارة الساحل", "BEAC", StickerRarity.RARE, StickerCollection.VOYAGE),
    StickerDef("st_137", "سفينة الفجر", "SAIL", StickerRarity.RARE, StickerCollection.VOYAGE),
    StickerDef("st_138", "جسر المعرفة", "BRDG", StickerRarity.RARE, StickerCollection.BRAIN),
    StickerDef("st_139", "مختبر الأفكار", "LAB", StickerRarity.RARE, StickerCollection.BRAIN),
    StickerDef("st_140", "كبسولة زمنية", "CAPS", StickerRarity.RARE, StickerCollection.BRAIN),
    StickerDef("st_141", "قفل فضي", "LOCK", StickerRarity.RARE, StickerCollection.BRAIN),
    StickerDef("st_142", "بحيرة السكون", "LAKE", StickerRarity.RARE, StickerCollection.NATURE),
    StickerDef("st_143", "وادي الضباب", "MIST", StickerRarity.RARE, StickerCollection.NATURE),
    StickerDef("st_144", "أرز الجبل", "CEDR", StickerRarity.RARE, StickerCollection.NATURE),
    StickerDef("st_145", "أوركيد ليلي", "ORCH", StickerRarity.RARE, StickerCollection.NATURE),
    StickerDef("st_146", "أوتار العود", "LUTE", StickerRarity.RARE, StickerCollection.CALM),
    StickerDef("st_147", "ساعة جيب", "WTCH", StickerRarity.RARE, StickerCollection.CALM),
    StickerDef("st_148", "شاي ماتشا", "MTCH", StickerRarity.RARE, StickerCollection.CALM),
    StickerDef("st_149", "حلقة زحل", "RING2", StickerRarity.RARE, StickerCollection.COSMOS),
    StickerDef("st_150", "مدار المريخ", "MARS", StickerRarity.RARE, StickerCollection.COSMOS),
    StickerDef("st_151", "كوكبة الفكر", "CNST", StickerRarity.RARE, StickerCollection.COSMOS),
    StickerDef("st_152", "مرآة الخيال", "MIRR", StickerRarity.RARE, StickerCollection.IMAGINATION),
    StickerDef("st_153", "ريشة طاووس", "PLUM", StickerRarity.RARE, StickerCollection.IMAGINATION),
    StickerDef("st_154", "مفتاح القصص", "TALE", StickerRarity.RARE, StickerCollection.IMAGINATION),
    StickerDef("st_155", "لوح رخامي", "SLAB", StickerRarity.RARE, StickerCollection.CRAFT),
    StickerDef("st_156", "ختم الشمع", "SEAL", StickerRarity.RARE, StickerCollection.ATELIER),

    // ===== NEON 1.2 EXPANSION — EPIC (+19 -> 40 Epic total) =====
    StickerDef("st_157", "نجمة النيون", "NEON", StickerRarity.EPIC, StickerCollection.COSMOS),
    StickerDef("st_158", "ثقب أبيض", "NOVA", StickerRarity.EPIC, StickerCollection.COSMOS),
    StickerDef("st_159", "كسوف كامل", "ECLP", StickerRarity.EPIC, StickerCollection.COSMOS),
    StickerDef("st_160", "قلعة السحاب", "CAST", StickerRarity.EPIC, StickerCollection.IMAGINATION),
    StickerDef("st_161", "جناح البجعة", "SWAN", StickerRarity.EPIC, StickerCollection.IMAGINATION),
    StickerDef("st_162", "بوابة العوالم", "PORT", StickerRarity.EPIC, StickerCollection.IMAGINATION),
    StickerDef("st_163", "سيف الحبر", "BLAD", StickerRarity.EPIC, StickerCollection.LEGENDS),
    StickerDef("st_164", "درع الخصوصية", "SHLD", StickerRarity.EPIC, StickerCollection.LEGENDS),
    StickerDef("st_165", "أسد الأتيليه", "LION", StickerRarity.EPIC, StickerCollection.LEGENDS),
    StickerDef("st_166", "عقل بلوري", "CRYS", StickerRarity.EPIC, StickerCollection.BRAIN),
    StickerDef("st_167", "أرشيف الخلود", "ARCHV", StickerRarity.EPIC, StickerCollection.BRAIN),
    StickerDef("st_168", "موسوعة حية", "ENCY", StickerRarity.EPIC, StickerCollection.WISDOM),
    StickerDef("st_169", "أسطرلاب ذهبي", "ASTR", StickerRarity.EPIC, StickerCollection.WISDOM),
    StickerDef("st_170", "ساعة فلكية", "ORRY", StickerRarity.EPIC, StickerCollection.CRAFT),
    StickerDef("st_171", "جوهرة الأميثست", "AMTH", StickerRarity.EPIC, StickerCollection.CRAFT),
    StickerDef("st_172", "غابة اليشم", "JADE", StickerRarity.EPIC, StickerCollection.NATURE),
    StickerDef("st_173", "بركان الإلهام", "LAVA", StickerRarity.EPIC, StickerCollection.NATURE),
    StickerDef("st_174", "معبد السكينة", "ZEN", StickerRarity.EPIC, StickerCollection.CALM),
    StickerDef("st_175", "سفينة النجوم", "STAR2", StickerRarity.EPIC, StickerCollection.VOYAGE),

    // ===== NEON 1.2 EXPANSION — LEGENDARY (+12 -> 26 Legendary total) =====
    StickerDef("st_176", "إمبراطور الروايات", "NOVL", StickerRarity.LEGENDARY, StickerCollection.LEGENDS),
    StickerDef("st_177", "حارس الأسرار", "VAULT", StickerRarity.LEGENDARY, StickerCollection.BRAIN),
    StickerDef("st_178", "فيلسوف العصر", "PHIL", StickerRarity.LEGENDARY, StickerCollection.WISDOM),
    StickerDef("st_179", "معماري المجرات", "COSM", StickerRarity.LEGENDARY, StickerCollection.COSMOS),
    StickerDef("st_180", "عنقاء البنفسج", "VPHX", StickerRarity.LEGENDARY, StickerCollection.IMAGINATION),
    StickerDef("st_181", "تاج الحبر الذهبي", "GINK", StickerRarity.LEGENDARY, StickerCollection.ATELIER),
    StickerDef("st_182", "بحّار اللانهاية", "INFT", StickerRarity.LEGENDARY, StickerCollection.VOYAGE),
    StickerDef("st_183", "مطرقة الإتقان", "FORG", StickerRarity.LEGENDARY, StickerCollection.CRAFT),
    StickerDef("st_184", "روح الغابة العظمى", "FRST", StickerRarity.LEGENDARY, StickerCollection.NATURE),
    StickerDef("st_185", "سيد السكون المطلق", "SILN", StickerRarity.LEGENDARY, StickerCollection.CALM),
    StickerDef("st_186", "شمس فاليث الأبدية", "VSUN", StickerRarity.LEGENDARY, StickerCollection.COSMOS),
    StickerDef("st_187", "صولجان الحكماء", "SCEP", StickerRarity.LEGENDARY, StickerCollection.WISDOM),

    // ===== NEON 1.2 EXPANSION — MYTHIC (+8 -> 14 Mythic total) =====
    StickerDef("st_188", "قلب النيون الخالد", "NEONX", StickerRarity.MYTHIC, StickerCollection.ATELIER),
    StickerDef("st_189", "أسطورة المليون كلمة", "1MLN", StickerRarity.MYTHIC, StickerCollection.LEGENDS),
    StickerDef("st_190", "سيد العام الكامل", "365D", StickerRarity.MYTHIC, StickerCollection.VOYAGE),
    StickerDef("st_191", "عرش العقل الثاني", "THRN", StickerRarity.MYTHIC, StickerCollection.BRAIN),
    StickerDef("st_192", "مكتبة اللانهاية", "OMNL", StickerRarity.MYTHIC, StickerCollection.WISDOM),
    StickerDef("st_193", "سوبرنوفا الإبداع", "SNVA", StickerRarity.MYTHIC, StickerCollection.COSMOS),
    StickerDef("st_194", "ريشة الخلود المطلقة", "EQUL", StickerRarity.MYTHIC, StickerCollection.IMAGINATION),
    StickerDef("st_195", "التاج الملكي الكامل", "APEXX", StickerRarity.MYTHIC, StickerCollection.LEGENDS),
)

@Serializable
data class GamificationState(
    val totalXp: Int = 0,
    val totalWords: Int = 0,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val lastActiveDate: String = "",
    val unlockedStickerIds: List<String> = emptyList(),
    val completedTreeIds: List<String> = emptyList(),
    // v5.1 Daily Word Goal, Adaptive Escalation & Writing Streak
    val dailyWordGoal: Int = 500,
    val autoIncreaseGoalEnabled: Boolean = true,
    val goalIncreaseStep: Int = 50,
    val goalIncreaseEveryDays: Int = 7,
    val dailyWordsToday: Int = 0,
    val dailyWordsDate: String = "",
    val dailyGoalStreak: Int = 0,
    val longestDailyGoalStreak: Int = 0,
    val dailyGoalLastMetDate: String = "",
    val totalGoalDaysCompleted: Int = 0,
    val dailyWordsHistory: Map<String, Int> = emptyMap(),
    // v6.0 «ريماي» Calm Milestones & Unseen Achievements Badge
    val unseenAchievementsCount: Int = 0,
    val unlockedMilestones: List<String> = emptyList(),
) {
    val level: Int
        get() = (totalXp / 200) + 1
    val xpIntoCurrentLevel: Int
        get() = totalXp % 200
    val levelProgress: Float
        get() = (xpIntoCurrentLevel / 200f).coerceIn(0f, 1f)

    fun wordsWrittenOn(dateKey: String): Int =
        if (dailyWordsDate == dateKey) dailyWordsToday else (dailyWordsHistory[dateKey] ?: 0)

    fun dailyGoalProgress(dateKey: String): Float {
        val goal = dailyWordGoal.coerceAtLeast(1)
        return (wordsWrittenOn(dateKey).toFloat() / goal.toFloat()).coerceIn(0f, 1f)
    }

    fun isDailyGoalMet(dateKey: String): Boolean =
        wordsWrittenOn(dateKey) >= dailyWordGoal.coerceAtLeast(1)
}

@Serializable
data class MoriyumiSettings(
    val themeMode: MoriyumiThemeMode = MoriyumiThemeMode.MORI_GLASS,
    val fontSizeSp: Float = 17f,
    val vaultName: String = "خزنة فاليث",
    val pinnedEmblemId: String = "",
    val reduceMotion: Boolean = false,
    val securityEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val autoLockMinutes: Int = 5,
    val pinSaltHex: String = "",
    val pinHashHex: String = "",
    val openTabIds: List<String> = emptyList(),
    val lastDriveBackupAtMs: Long = 0L,
    // v5.1 Focus Writing Timer & First-Launch Guided Tour Assistant
    val focusLeaveGraceMinutes: Int = 2,
    val focusRepeatWarningMinutes: Int = 2,
    val focusCustomReturnMessage: String = "",
    val hasCompletedOnboardingTour: Boolean = false,
    // Quiet Achievements mode (optional silent unlock without sound/banner interruptions; off by default so achievement chimes & celebrations work out of the box)
    val quietAchievements: Boolean = false,
    // v7.0 «رين» Zen Mori Glass, Home View Mode, Bionic Reading, SAF Folder Mirror
    val homeViewMode: String = "LIST",
    val bionicReadingEnabled: Boolean = false,
    val safMirrorTreeUri: String = "",
    // Stage 3 Security Hardening (VÆLITH RC1)
    val failedPinAttempts: Int = 0,
    val pinLockoutUntilMs: Long = 0L,
    val pinLockoutUntilElapsedMs: Long = 0L,
    val pinLockoutBootCount: Int = -1,
    val pinUpgradeRecommended: Boolean = false,
    val recoveryKeyEnabled: Boolean = false,
    // v1.0.1 Global Multilingual Support (12 languages + System Default)
    val appLanguage: String = VaelithLanguage.SYSTEM.tag,
    // v1.1 Writer's Atelier Edition (Office Word theme, Novel Paper Tint, Simple Mode, Title-First, Counter Unit, Book PDF)
    val simpleModeEnabled: Boolean = false,
    val askTitleBeforeNewNote: Boolean = true,
    val counterUnitMode: String = CounterUnitMode.BOTH.name,
    val writingPaperTint: String = WritingPaperTint.THEME_DEFAULT.name,
    val writingLineSpacing: String = WritingLineSpacing.COMFORTABLE.name,
    val writingTextAlign: String = WritingTextAlign.START.name,
    val pdfFlipHorizontal: Boolean = true,
    val writingFontFamily: String = WritingFontFamily.SANS.name,
    val focusParagraphMode: Boolean = false,
    // v1.2 «نيون» (Neon) — Workspace Profiles, Motion/Haptics Presets, Interactive Notch & Solar Speeds
    val workspaceProfile: String = WorkspaceProfile.FULL_STUDIO.name,
    val motionPreset: String = VaelithMotionPreset.FULL.name,
    val hapticsPreset: String = VaelithHapticsPreset.SOFT.name,
    val interactiveNotchEnabled: Boolean = true,
    val solarSpeedMultiplier: Float = 0.30f,
    val activeCustomFontId: String = "",
    val decoyPinSaltHex: String = "",
    val decoyPinHashHex: String = "",
) {
    val resolvedCounterUnitMode: CounterUnitMode
        get() = runCatching { CounterUnitMode.valueOf(counterUnitMode) }.getOrDefault(CounterUnitMode.BOTH)
    val resolvedWritingPaperTint: WritingPaperTint
        get() = runCatching { WritingPaperTint.valueOf(writingPaperTint) }.getOrDefault(WritingPaperTint.THEME_DEFAULT)
    val resolvedWritingLineSpacing: WritingLineSpacing
        get() = runCatching { WritingLineSpacing.valueOf(writingLineSpacing) }.getOrDefault(WritingLineSpacing.COMFORTABLE)
    val resolvedWritingTextAlign: WritingTextAlign
        get() = runCatching { WritingTextAlign.valueOf(writingTextAlign) }.getOrDefault(WritingTextAlign.START)
    val resolvedWritingFontFamily: WritingFontFamily
        get() = runCatching { WritingFontFamily.valueOf(writingFontFamily) }.getOrDefault(WritingFontFamily.SANS)
    val resolvedWorkspaceProfile: WorkspaceProfile
        get() = WorkspaceProfile.fromStored(workspaceProfile)
    val resolvedMotionPreset: VaelithMotionPreset
        get() = when {
            motionPreset == VaelithMotionPreset.REDUCED.name -> VaelithMotionPreset.REDUCED
            reduceMotion -> VaelithMotionPreset.OFF
            else -> VaelithMotionPreset.fromStored(motionPreset)
        }
    val resolvedHapticsPreset: VaelithHapticsPreset
        get() = VaelithHapticsPreset.fromStored(hapticsPreset)
}

@Serializable
data class MoriyumiBackupBundle(
    val version: Int = 7,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val notes: List<NoteItem> = emptyList(),
    val folders: List<FolderItem> = emptyList(),
    val tags: List<TagItem> = emptyList(),
    val diagrams: List<DiagramDocument> = emptyList(),
    val inkNotebooks: List<InkNotebook> = emptyList(),
    val flashcards: List<FlashcardItem> = emptyList(),
    val customPlanets: List<CustomPlanetRecord> = emptyList(),
    val gamification: GamificationState = GamificationState(),
    val authorStudio: AuthorStudioWorkspace = AuthorStudioWorkspace(),
    val snapshots: List<NoteSnapshot> = emptyList(),
)

fun countWords(text: String): Int {
    val clean = VaelithParagraphAlignCodec.stripMetadata(text)
    var count = 0
    var inWord = false
    for (i in 0 until clean.length) {
        val ws = clean[i].isWhitespace()
        if (!ws && !inWord) {
            count++
            inWord = true
        } else if (ws) {
            inWord = false
        }
    }
    return count
}

fun deriveDisplayTitle(explicitTitle: String, content: String): String {
    val cleanTitle = explicitTitle.trim()
    if (cleanTitle.isNotEmpty()) return cleanTitle
    val cleanContent = VaelithParagraphAlignCodec.stripMetadata(content)
    val firstLine = cleanContent.lineSequence()
        .map { it.trim().trimStart('#', '>', '-', '*', ' ', '\t') }
        .firstOrNull { it.isNotBlank() }
        .orEmpty()
    return firstLine.take(64).ifBlank { tr("ملاحظة جديدة") }
}

fun estimateReadingTimeMinutes(text: String): Int {
    val words = countWords(text)
    if (words <= 0) return 1
    return ((words + 179) / 180).coerceAtLeast(1)
}

fun formatTimeSpent(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    val s = safe % 60L
    return when {
        h > 0L -> trf("%1\$sس %2\$sد", h, m)
        m > 0L -> trf("%1\$sد %2\$sث", m, s)
        else -> trf("%1\$sث", s)
    }
}
