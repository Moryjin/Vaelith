package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.tr

import com.moryjin.moriyumi.core.model.GamificationState
import com.moryjin.moriyumi.core.model.MORIYUMI_STICKERS_POOL
import com.moryjin.moriyumi.core.model.MoriyumiBackupBundle
import com.moryjin.moriyumi.core.model.StickerDef
import com.moryjin.moriyumi.core.model.StickerRarity
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.random.Random

enum class MilestoneMetric {
    WORDS,
    STREAK,
    DAILY_GOALS,
    XP,
    TREES,
    STICKERS,
}

data class AchievementMilestoneDef(
    val id: String,
    val titleAr: String,
    val subtitleAr: String,
    val targetValue: Int,
    val isStreak: Boolean = false,
    val rarity: StickerRarity = StickerRarity.COMMON,
    val metric: MilestoneMetric = if (isStreak) MilestoneMetric.STREAK else MilestoneMetric.WORDS,
)

data class AchievementMilestoneProgress(
    val def: AchievementMilestoneDef,
    val currentValue: Int,
    val isUnlocked: Boolean,
) {
    val progress: Float
        get() = (currentValue.toFloat() / def.targetValue.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
}

/**
 * Moriyumi v6.0 «ريماي» Pure Offline Calm Gamification Engine.
 * Replaces noisy per-40-word popups with genuine, well-paced milestones + silent unseen counter.
 */
object MoriyumiGamificationEngine {
    val MILESTONES: List<AchievementMilestoneDef> = listOf(
        // ===== WORDS (18 milestones: 100 -> 1,000,000) =====
        AchievementMilestoneDef("ms_words_100", "الشرارة الأولى", "اكتب 100 كلمة في خزنتك", 100, false, StickerRarity.COMMON, MilestoneMetric.WORDS),
        AchievementMilestoneDef("ms_words_250", "نبض الحبر", "اكتب 250 كلمة إجمالية", 250, false, StickerRarity.COMMON, MilestoneMetric.WORDS),
        AchievementMilestoneDef("ms_words_500", "بداية كاتب", "اكتب 500 كلمة إجمالية", 500, false, StickerRarity.COMMON, MilestoneMetric.WORDS),
        AchievementMilestoneDef("ms_words_1000", "نادي الألف كلمة", "اكتب 1,000 كلمة إجمالية", 1_000, false, StickerRarity.RARE, MilestoneMetric.WORDS),
        AchievementMilestoneDef("ms_words_2500", "حبر متدفق", "اكتب 2,500 كلمة إجمالية", 2_500, false, StickerRarity.RARE, MilestoneMetric.WORDS),
        AchievementMilestoneDef("ms_words_5000", "مؤلّف واثق", "اكتب 5,000 كلمة إجمالية", 5_000, false, StickerRarity.EPIC, MilestoneMetric.WORDS),
        AchievementMilestoneDef("ms_words_7500", "كاتب متمرّس", "اكتب 7,500 كلمة إجمالية", 7_500, false, StickerRarity.EPIC, MilestoneMetric.WORDS),
        AchievementMilestoneDef("ms_words_10000", "عشرة آلاف كلمة", "اكتب 10,000 كلمة إجمالية", 10_000, false, StickerRarity.EPIC, MilestoneMetric.WORDS),
        AchievementMilestoneDef("ms_words_15000", "قصة قصيرة كاملة", "اكتب 15,000 كلمة إجمالية", 15_000, false, StickerRarity.EPIC, MilestoneMetric.WORDS),
        AchievementMilestoneDef("ms_words_25000", "مخطوطة كاملة", "اكتب 25,000 كلمة إجمالية", 25_000, false, StickerRarity.LEGENDARY, MilestoneMetric.WORDS),
        AchievementMilestoneDef("ms_words_40000", "نوفيلا متكاملة", "اكتب 40,000 كلمة إجمالية", 40_000, false, StickerRarity.LEGENDARY, MilestoneMetric.WORDS),
        AchievementMilestoneDef("ms_words_50000", "روائي فاليث", "اكتب 50,000 كلمة إجمالية", 50_000, false, StickerRarity.LEGENDARY, MilestoneMetric.WORDS),
        AchievementMilestoneDef("ms_words_75000", "كاتب ملاحم", "اكتب 75,000 كلمة إجمالية", 75_000, false, StickerRarity.LEGENDARY, MilestoneMetric.WORDS),
        AchievementMilestoneDef("ms_words_100000", "أسطورة الكلمات", "اكتب 100,000 كلمة إجمالية", 100_000, false, StickerRarity.MYTHIC, MilestoneMetric.WORDS),
        AchievementMilestoneDef("ms_words_150000", "عميد المخطوطات", "اكتب 150,000 كلمة إجمالية", 150_000, false, StickerRarity.MYTHIC, MilestoneMetric.WORDS),
        AchievementMilestoneDef("ms_words_250000", "مكتبة حيّة", "اكتب 250,000 كلمة إجمالية", 250_000, false, StickerRarity.MYTHIC, MilestoneMetric.WORDS),
        AchievementMilestoneDef("ms_words_500000", "نصف مليون كلمة", "اكتب 500,000 كلمة إجمالية", 500_000, false, StickerRarity.MYTHIC, MilestoneMetric.WORDS),
        AchievementMilestoneDef("ms_words_1000000", "مليونير الكلمات", "اكتب 1,000,000 كلمة إجمالية", 1_000_000, false, StickerRarity.MYTHIC, MilestoneMetric.WORDS),

        // ===== STREAKS (13 milestones: 3 -> 365 days) =====
        AchievementMilestoneDef("ms_streak_3", "إيقاع هادئ", "حافظ على سلسلة كتابة 3 أيام", 3, true, StickerRarity.COMMON, MilestoneMetric.STREAK),
        AchievementMilestoneDef("ms_streak_5", "خطوة ثابتة", "حافظ على سلسلة كتابة 5 أيام", 5, true, StickerRarity.COMMON, MilestoneMetric.STREAK),
        AchievementMilestoneDef("ms_streak_7", "أسبوع التزام", "حافظ على سلسلة كتابة 7 أيام", 7, true, StickerRarity.RARE, MilestoneMetric.STREAK),
        AchievementMilestoneDef("ms_streak_10", "عشرة أيام متواصلة", "حافظ على سلسلة كتابة 10 أيام", 10, true, StickerRarity.RARE, MilestoneMetric.STREAK),
        AchievementMilestoneDef("ms_streak_14", "عادة راسخة", "حافظ على سلسلة كتابة 14 يوماً", 14, true, StickerRarity.EPIC, MilestoneMetric.STREAK),
        AchievementMilestoneDef("ms_streak_21", "ثلاثة أسابيع إتقان", "حافظ على سلسلة كتابة 21 يوماً", 21, true, StickerRarity.EPIC, MilestoneMetric.STREAK),
        AchievementMilestoneDef("ms_streak_30", "شهر من الإبداع", "حافظ على سلسلة كتابة 30 يوماً", 30, true, StickerRarity.LEGENDARY, MilestoneMetric.STREAK),
        AchievementMilestoneDef("ms_streak_45", "نفس طويل", "حافظ على سلسلة كتابة 45 يوماً", 45, true, StickerRarity.LEGENDARY, MilestoneMetric.STREAK),
        AchievementMilestoneDef("ms_streak_60", "شهران بلا توقف", "حافظ على سلسلة كتابة 60 يوماً", 60, true, StickerRarity.LEGENDARY, MilestoneMetric.STREAK),
        AchievementMilestoneDef("ms_streak_90", "موسم كامل", "حافظ على سلسلة كتابة 90 يوماً", 90, true, StickerRarity.LEGENDARY, MilestoneMetric.STREAK),
        AchievementMilestoneDef("ms_streak_100", "مائة يوم مضيء", "حافظ على سلسلة كتابة 100 يوم", 100, true, StickerRarity.MYTHIC, MilestoneMetric.STREAK),
        AchievementMilestoneDef("ms_streak_180", "نصف عام من الكتابة", "حافظ على سلسلة كتابة 180 يوماً", 180, true, StickerRarity.MYTHIC, MilestoneMetric.STREAK),
        AchievementMilestoneDef("ms_streak_365", "أسطورة العام الكامل", "حافظ على سلسلة كتابة 365 يوماً", 365, true, StickerRarity.MYTHIC, MilestoneMetric.STREAK),

        // ===== DAILY GOALS COMPLETED (9 milestones: 1 -> 200 goals) =====
        AchievementMilestoneDef("ms_goal_1", "أول هدف مكتمل", "أكمل هدفك اليومي مرة واحدة", 1, false, StickerRarity.COMMON, MilestoneMetric.DAILY_GOALS),
        AchievementMilestoneDef("ms_goal_3", "انضباط ثلاثي", "أكمل هدفك اليومي 3 مرات", 3, false, StickerRarity.COMMON, MilestoneMetric.DAILY_GOALS),
        AchievementMilestoneDef("ms_goal_7", "بطل الأسبوع", "أكمل هدفك اليومي 7 مرات", 7, false, StickerRarity.RARE, MilestoneMetric.DAILY_GOALS),
        AchievementMilestoneDef("ms_goal_14", "قوة الاستمرار", "أكمل هدفك اليومي 14 مرة", 14, false, StickerRarity.RARE, MilestoneMetric.DAILY_GOALS),
        AchievementMilestoneDef("ms_goal_21", "إيقاع الأبطال", "أكمل هدفك اليومي 21 مرة", 21, false, StickerRarity.EPIC, MilestoneMetric.DAILY_GOALS),
        AchievementMilestoneDef("ms_goal_30", "ثلاثون انتصاراً", "أكمل هدفك اليومي 30 مرة", 30, false, StickerRarity.EPIC, MilestoneMetric.DAILY_GOALS),
        AchievementMilestoneDef("ms_goal_50", "خمسون يوماً منجزاً", "أكمل هدفك اليومي 50 مرة", 50, false, StickerRarity.LEGENDARY, MilestoneMetric.DAILY_GOALS),
        AchievementMilestoneDef("ms_goal_100", "مئوية الأهداف", "أكمل هدفك اليومي 100 مرة", 100, false, StickerRarity.LEGENDARY, MilestoneMetric.DAILY_GOALS),
        AchievementMilestoneDef("ms_goal_200", "قائد الإنجازات", "أكمل هدفك اليومي 200 مرة", 200, false, StickerRarity.MYTHIC, MilestoneMetric.DAILY_GOALS),

        // ===== VAULT XP MASTERY (8 milestones: 300 -> 50,000 XP) =====
        AchievementMilestoneDef("ms_xp_300", "رتبة مبتدئ فاليث", "اجمع 300 نقطة خبرة", 300, false, StickerRarity.COMMON, MilestoneMetric.XP),
        AchievementMilestoneDef("ms_xp_750", "رتبة باحث", "اجمع 750 نقطة خبرة", 750, false, StickerRarity.COMMON, MilestoneMetric.XP),
        AchievementMilestoneDef("ms_xp_1500", "رتبة كاتب محترف", "اجمع 1,500 نقطة خبرة", 1_500, false, StickerRarity.RARE, MilestoneMetric.XP),
        AchievementMilestoneDef("ms_xp_3000", "رتبة مهندس المعرفة", "اجمع 3,000 نقطة خبرة", 3_000, false, StickerRarity.RARE, MilestoneMetric.XP),
        AchievementMilestoneDef("ms_xp_6000", "رتبة خبير الأتيليه", "اجمع 6,000 نقطة خبرة", 6_000, false, StickerRarity.EPIC, MilestoneMetric.XP),
        AchievementMilestoneDef("ms_xp_12000", "رتبة حكيم الخزنة", "اجمع 12,000 نقطة خبرة", 12_000, false, StickerRarity.EPIC, MilestoneMetric.XP),
        AchievementMilestoneDef("ms_xp_25000", "رتبة أستاذ فاليث", "اجمع 25,000 نقطة خبرة", 25_000, false, StickerRarity.LEGENDARY, MilestoneMetric.XP),
        AchievementMilestoneDef("ms_xp_50000", "رتبة أسطورة النيون", "اجمع 50,000 نقطة خبرة", 50_000, false, StickerRarity.MYTHIC, MilestoneMetric.XP),

        // ===== IDEA TREES & COLLECTIBLE ALBUM (9 milestones) =====
        AchievementMilestoneDef("ms_tree_1", "أول شجرة مزهرة", "أكمل أول شجرة أفكار", 1, false, StickerRarity.RARE, MilestoneMetric.TREES),
        AchievementMilestoneDef("ms_tree_3", "بستاني الأفكار", "أكمل 3 أشجار أفكار", 3, false, StickerRarity.EPIC, MilestoneMetric.TREES),
        AchievementMilestoneDef("ms_tree_5", "حارس الغابة الكبرى", "أكمل 5 أشجار أفكار", 5, false, StickerRarity.LEGENDARY, MilestoneMetric.TREES),
        AchievementMilestoneDef("ms_st_10", "جامع شارات ناشئ", "افتح 10 ملصقات في الألبوم", 10, false, StickerRarity.COMMON, MilestoneMetric.STICKERS),
        AchievementMilestoneDef("ms_st_25", "جامع شارات شغوف", "افتح 25 ملصقاً في الألبوم", 25, false, StickerRarity.RARE, MilestoneMetric.STICKERS),
        AchievementMilestoneDef("ms_st_50", "أمين معرض الشارات", "افتح 50 ملصقاً في الألبوم", 50, false, StickerRarity.EPIC, MilestoneMetric.STICKERS),
        AchievementMilestoneDef("ms_st_100", "نادي المائة شارة", "افتح 100 ملصق في الألبوم", 100, false, StickerRarity.LEGENDARY, MilestoneMetric.STICKERS),
        AchievementMilestoneDef("ms_st_150", "خزانة الكنوز النادرة", "افتح 150 ملصقاً في الألبوم", 150, false, StickerRarity.LEGENDARY, MilestoneMetric.STICKERS),
        AchievementMilestoneDef("ms_st_200", "الختم الكامل للألبوم", "افتح جميع الملصقات الـ 200", 200, false, StickerRarity.MYTHIC, MilestoneMetric.STICKERS),
    )

    private fun metricValue(state: GamificationState, metric: MilestoneMetric): Int = when (metric) {
        MilestoneMetric.WORDS -> state.totalWords
        MilestoneMetric.STREAK -> maxOf(state.currentStreak, state.longestStreak)
        MilestoneMetric.DAILY_GOALS -> state.totalGoalDaysCompleted
        MilestoneMetric.XP -> state.totalXp
        MilestoneMetric.TREES -> state.completedTreeIds.size
        MilestoneMetric.STICKERS -> state.unlockedStickerIds.size
    }

    fun milestoneProgressList(state: GamificationState): List<AchievementMilestoneProgress> {
        val unlockedIds = state.unlockedMilestones.toSet()
        return MILESTONES.map { def ->
            val current = metricValue(state, def.metric)
            AchievementMilestoneProgress(
                def = def,
                currentValue = current,
                isUnlocked = def.id in unlockedIds || current >= def.targetValue,
            )
        }
    }

    fun recordWritingSession(
        current: GamificationState,
        addedWords: Int,
        todayKey: String,
        yesterdayKey: String,
        roll: Double = Random.nextDouble(),
    ): Pair<GamificationState, StickerDef?> {
        val safeWords = addedWords.coerceAtLeast(0)
        val nextStreak = when (current.lastActiveDate) {
            todayKey -> current.currentStreak.coerceAtLeast(1)
            yesterdayKey -> current.currentStreak + 1
            else -> 1
        }
        val nextLongest = maxOf(nextStreak, current.longestStreak)
        val baseXp = (safeWords / 4).coerceAtLeast(if (safeWords > 0) 5 else 0)

        var unlocked: StickerDef? = null
        val unlockedSet = current.unlockedStickerIds.toMutableSet()
        val unlockedMilestones = current.unlockedMilestones.toMutableSet()
        val prevWords = current.totalWords
        val newTotalWords = prevWords + safeWords

        // v5.1 Daily Word Goal, Streak & Adaptive Progressive Escalation (computed first so DAILY_GOALS & XP milestones evaluate accurately)
        val effectiveGoal = current.dailyWordGoal.coerceAtLeast(50)
        val baseTodayWords = if (current.dailyWordsDate == todayKey) {
            current.dailyWordsToday
        } else {
            current.dailyWordsHistory[todayKey] ?: 0
        }
        val newTodayWords = baseTodayWords + safeWords
        val updatedHistory = current.dailyWordsHistory.toMutableMap().apply {
            this[todayKey] = newTodayWords
        }.entries
            .sortedByDescending { it.key }
            .take(90)
            .associate { it.key to it.value }

        var nextGoalStreak = current.dailyGoalStreak
        var nextLongestGoalStreak = current.longestDailyGoalStreak
        var nextGoalLastMetDate = current.dailyGoalLastMetDate
        var nextTotalGoalDays = current.totalGoalDaysCompleted
        var nextDailyWordGoal = effectiveGoal
        var dailyGoalBonusXp = 0

        if (newTodayWords >= effectiveGoal && current.dailyGoalLastMetDate != todayKey) {
            nextGoalStreak = when (current.dailyGoalLastMetDate) {
                yesterdayKey -> current.dailyGoalStreak + 1
                else -> 1
            }
            nextLongestGoalStreak = maxOf(nextGoalStreak, current.longestDailyGoalStreak)
            nextGoalLastMetDate = todayKey
            nextTotalGoalDays = current.totalGoalDaysCompleted + 1
            dailyGoalBonusXp = DAILY_GOAL_COMPLETION_XP

            val stepPeriod = current.goalIncreaseEveryDays.coerceAtLeast(1)
            val stepDelta = current.goalIncreaseStep.coerceAtLeast(10)
            if (current.autoIncreaseGoalEnabled && nextTotalGoalDays % stepPeriod == 0) {
                nextDailyWordGoal = (effectiveGoal + stepDelta).coerceAtMost(20_000)
            }
        }

        val provisionalXp = current.totalXp + baseXp + dailyGoalBonusXp

        // Calm milestone detection across all 6 metrics: at most ONE meaningful milestone award per write save — zero spam.
        // All 6 metrics rely uniformly on `ms.id !in unlockedMilestones` + `value >= ms.targetValue` so multi-threshold
        // saves, bonus XP crossings, and app upgrades never permanently skip rewards.
        val newlyCrossedMilestone = MILESTONES.firstOrNull { ms ->
            if (ms.id in unlockedMilestones) return@firstOrNull false
            when (ms.metric) {
                MilestoneMetric.WORDS -> newTotalWords >= ms.targetValue
                MilestoneMetric.STREAK -> nextLongest >= ms.targetValue
                MilestoneMetric.DAILY_GOALS -> nextTotalGoalDays >= ms.targetValue
                MilestoneMetric.XP -> provisionalXp >= ms.targetValue
                MilestoneMetric.TREES -> current.completedTreeIds.size >= ms.targetValue
                MilestoneMetric.STICKERS -> unlockedSet.size >= ms.targetValue
            }
        }

        var unseenDelta = 0
        if (newlyCrossedMilestone != null) {
            unlockedMilestones.add(newlyCrossedMilestone.id)
            unseenDelta += 1
            if (unlockedSet.size < MORIYUMI_STICKERS_POOL.size) {
                val targetRarity = if (roll < 0.03) StickerRarity.MYTHIC else newlyCrossedMilestone.rarity
                val candidates = MORIYUMI_STICKERS_POOL.filter { it.rarity == targetRarity && it.id !in unlockedSet }
                    .ifEmpty { MORIYUMI_STICKERS_POOL.filter { it.id !in unlockedSet } }
                if (candidates.isNotEmpty()) {
                    val chosen = candidates[(roll * 1000).toInt().coerceAtLeast(0) % candidates.size]
                    unlocked = chosen
                    unlockedSet.add(chosen.id)
                }
            }
        }

        val bonusXp = unlocked?.rarity?.xpBonus ?: 0

        val nextState = current.copy(
            totalXp = provisionalXp + bonusXp,
            totalWords = newTotalWords,
            currentStreak = nextStreak,
            longestStreak = nextLongest,
            lastActiveDate = todayKey,
            unlockedStickerIds = unlockedSet.toList(),
            dailyWordGoal = nextDailyWordGoal,
            dailyWordsToday = newTodayWords,
            dailyWordsDate = todayKey,
            dailyGoalStreak = nextGoalStreak,
            longestDailyGoalStreak = nextLongestGoalStreak,
            dailyGoalLastMetDate = nextGoalLastMetDate,
            totalGoalDaysCompleted = nextTotalGoalDays,
            dailyWordsHistory = updatedHistory,
            unseenAchievementsCount = current.unseenAchievementsCount + unseenDelta,
            unlockedMilestones = unlockedMilestones.toList(),
        )
        return nextState to unlocked
    }

    const val DAILY_GOAL_COMPLETION_XP: Int = 120

    fun updateDailyGoalConfig(
        current: GamificationState,
        dailyWordGoal: Int,
        autoIncreaseEnabled: Boolean,
        increaseStep: Int,
        increaseEveryDays: Int,
    ): GamificationState = current.copy(
        dailyWordGoal = dailyWordGoal.coerceIn(50, 20_000),
        autoIncreaseGoalEnabled = autoIncreaseEnabled,
        goalIncreaseStep = increaseStep.coerceIn(10, 2_000),
        goalIncreaseEveryDays = increaseEveryDays.coerceIn(1, 90),
    )

    /**
     * Awards a guaranteed milestone sticker (e.g. first document import, 1,000+ word note,
     * 7-day streak) without breaking streak or XP invariants.
     */
    fun unlockMilestoneSticker(
        current: GamificationState,
        preferredRarity: StickerRarity = StickerRarity.RARE,
        roll: Double = Random.nextDouble(),
    ): Pair<GamificationState, StickerDef?> {
        val unlockedSet = current.unlockedStickerIds.toMutableSet()
        if (unlockedSet.size >= MORIYUMI_STICKERS_POOL.size) return current to null
        val candidates = MORIYUMI_STICKERS_POOL.filter { it.rarity == preferredRarity && it.id !in unlockedSet }
            .ifEmpty { MORIYUMI_STICKERS_POOL.filter { it.id !in unlockedSet } }
        val chosen = candidates[(roll * 1000).toInt().coerceAtLeast(0) % candidates.size]
        unlockedSet.add(chosen.id)
        val nextState = current.copy(
            totalXp = current.totalXp + chosen.rarity.xpBonus,
            unlockedStickerIds = unlockedSet.toList(),
            unseenAchievementsCount = current.unseenAchievementsCount + 1,
        )
        return nextState to chosen
    }
}

/**
 * Pure Offline Backup Encoder/Decoder (backward-compatible with v2.x, v3.x & v4.x bundles).
 */
object MoriyumiBackupEngine {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }

    fun encode(bundle: MoriyumiBackupBundle): String = json.encodeToString(bundle)
    fun decode(rawJson: String): Result<MoriyumiBackupBundle> = runCatching {
        val clean = rawJson.trimStart('\uFEFF').trim()
        require(clean.startsWith("{")) { tr("ملف النسخة الاحتياطية غير صالح") }
        val root = json.parseToJsonElement(clean)
        require(root is kotlinx.serialization.json.JsonObject) { tr("تنسيق النسخة الاحتياطية غير صالح") }
        val hasVersion = "version" in root
        val hasCollection = "notes" in root || "folders" in root || "tags" in root ||
            "gamification" in root || "diagrams" in root || "inkNotebooks" in root ||
            "flashcards" in root || "authorStudio" in root
        require(hasVersion && hasCollection) {
            tr("هذا الملف لا يحتوي على بنية نسخة احتياطية صالحة لـ VÆLITH")
        }
        json.decodeFromString<MoriyumiBackupBundle>(clean)
    }
}
