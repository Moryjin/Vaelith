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

data class AchievementMilestoneDef(
    val id: String,
    val titleAr: String,
    val subtitleAr: String,
    val targetValue: Int,
    val isStreak: Boolean = false,
    val rarity: StickerRarity = StickerRarity.COMMON,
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
        AchievementMilestoneDef("ms_words_100", "الشرارة الأولى", "اكتب 100 كلمة في خزنتك", 100, false, StickerRarity.COMMON),
        AchievementMilestoneDef("ms_words_500", "بداية كاتب", "اكتب 500 كلمة إجمالية", 500, false, StickerRarity.COMMON),
        AchievementMilestoneDef("ms_words_1000", "نادي الألف كلمة", "اكتب 1,000 كلمة إجمالية", 1_000, false, StickerRarity.RARE),
        AchievementMilestoneDef("ms_words_2500", "حبر متدفق", "اكتب 2,500 كلمة إجمالية", 2_500, false, StickerRarity.RARE),
        AchievementMilestoneDef("ms_words_5000", "مؤلّف واثق", "اكتب 5,000 كلمة إجمالية", 5_000, false, StickerRarity.EPIC),
        AchievementMilestoneDef("ms_words_10000", "عشرة آلاف كلمة", "اكتب 10,000 كلمة إجمالية", 10_000, false, StickerRarity.EPIC),
        AchievementMilestoneDef("ms_words_25000", "مخطوطة كاملة", "اكتب 25,000 كلمة إجمالية", 25_000, false, StickerRarity.LEGENDARY),
        AchievementMilestoneDef("ms_words_50000", "روائي فاليث", "اكتب 50,000 كلمة إجمالية", 50_000, false, StickerRarity.LEGENDARY),
        AchievementMilestoneDef("ms_words_100000", "أسطورة الكلمات", "اكتب 100,000 كلمة إجمالية", 100_000, false, StickerRarity.MYTHIC),
        AchievementMilestoneDef("ms_streak_3", "إيقاع هادئ", "حافظ على سلسلة كتابة 3 أيام", 3, true, StickerRarity.COMMON),
        AchievementMilestoneDef("ms_streak_7", "أسبوع التزام", "حافظ على سلسلة كتابة 7 أيام", 7, true, StickerRarity.RARE),
        AchievementMilestoneDef("ms_streak_14", "عادة راسخة", "حافظ على سلسلة كتابة 14 يوماً", 14, true, StickerRarity.EPIC),
        AchievementMilestoneDef("ms_streak_30", "شهر من الإبداع", "حافظ على سلسلة كتابة 30 يوماً", 30, true, StickerRarity.LEGENDARY),
        AchievementMilestoneDef("ms_streak_100", "مائة يوم مضيء", "حافظ على سلسلة كتابة 100 يوم", 100, true, StickerRarity.MYTHIC),
    )

    fun milestoneProgressList(state: GamificationState): List<AchievementMilestoneProgress> {
        val unlockedIds = state.unlockedMilestones.toSet()
        return MILESTONES.map { def ->
            val current = if (def.isStreak) maxOf(state.currentStreak, state.longestStreak) else state.totalWords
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

        // Calm milestone detection: at most ONE meaningful milestone award per write save — zero spam,
        // while never permanently skipping word milestones when a large paste crosses multiple thresholds at once.
        val newlyCrossedMilestone = MILESTONES.firstOrNull { ms ->
            if (ms.id in unlockedMilestones) return@firstOrNull false
            if (ms.isStreak) {
                nextLongest >= ms.targetValue && current.longestStreak < ms.targetValue
            } else {
                newTotalWords >= ms.targetValue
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

        // v5.1 Daily Word Goal, Streak & Adaptive Progressive Escalation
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

        val nextState = current.copy(
            totalXp = current.totalXp + baseXp + bonusXp + dailyGoalBonusXp,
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
        json.decodeFromString<MoriyumiBackupBundle>(rawJson)
    }
}
