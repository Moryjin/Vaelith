package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.AuthorStudioWorkspace
import com.moryjin.moriyumi.core.model.BookChapterRef
import com.moryjin.moriyumi.core.model.BookProjectRecord
import com.moryjin.moriyumi.core.model.StoryBibleEntity
import com.moryjin.moriyumi.core.model.StoryEntityKind
import com.moryjin.moriyumi.core.model.StoryTimelineEvent
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil

/**
 * VÆLITH 1.2 «NEON» — Complete Offline Author Suite Engine.
 * Shared pure-Kotlin (Android API 24+ & Windows JVM, zero java.time, zero network):
 * 1. Dual Timeline Ordering (Chronological vs Narrative Reading Order) + Auto Character Age & Continuity Conflict Detector (Aeon Timeline).
 * 2. Deadline-Aware Dynamic Daily Word Quota & Rest-Day Pacer (Ulysses).
 * 3. Series-Level Shared Story Bible & Timeline Resolver (World Anvil / Campfire).
 * 4. Visual Corkboard Index-Card Reordering & Status Flow (Scrivener).
 */
object VaelithAuthorSuiteEngine {

    enum class TimelineSortMode {
        CHRONOLOGICAL,
        NARRATIVE,
    }

    enum class CharacterAgeStatus {
        ALIVE,
        NOT_BORN_YET,
        DECEASED,
        UNKNOWN_BIRTH,
    }

    data class CharacterAgeAtEvent(
        val entityId: String,
        val characterName: String,
        val ageYears: Int?,
        val status: CharacterAgeStatus,
    )

    enum class ChronologyConflictKind {
        APPEARS_BEFORE_BIRTH,
        APPEARS_AFTER_DEATH,
        INVALID_CHARACTER_LIFESPAN,
    }

    data class ChronologyConflict(
        val kind: ChronologyConflictKind,
        val entityId: String,
        val entityName: String,
        val eventId: String?,
        val eventTitle: String?,
        val detail: String,
    )

    data class TimelineEventView(
        val event: StoryTimelineEvent,
        val characterAges: List<CharacterAgeAtEvent>,
        val isFlashbackJump: Boolean,
        val conflicts: List<ChronologyConflict>,
    )

    enum class DeadlinePaceStatus {
        NO_DEADLINE,
        COMPLETED,
        ON_TRACK,
        BEHIND,
        OVERDUE,
    }

    data class BookDeadlinePace(
        val targetWordCount: Int,
        val currentWordCount: Int,
        val remainingWords: Int,
        val progressRatio: Float,
        val deadlineEpochDay: Long?,
        val todayEpochDay: Long,
        val calendarDaysRemaining: Int,
        val writingDaysRemaining: Int,
        val requiredWordsPerWritingDay: Int,
        val status: DeadlinePaceStatus,
    )

    // ==================== 1. SERIES-LEVEL RESOLUTION (WORLD ANVIL) ====================

    fun listSeriesNames(workspace: AuthorStudioWorkspace): List<String> =
        workspace.books
            .map { it.seriesName.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .sorted()

    fun booksInSameSeries(workspace: AuthorStudioWorkspace, book: BookProjectRecord): List<BookProjectRecord> {
        val series = book.seriesName.trim()
        if (series.isEmpty()) return listOf(book)
        return workspace.books.filter { it.seriesName.trim().equals(series, ignoreCase = true) }
    }

    /**
     * Resolves all Story Bible entities visible for [book]:
     * - Every entity directly owned by [book.id]
     * - Plus every entity belonging to another book in the same non-blank `seriesName`
     *   when `seriesScope == true` (or all series-tagged lore across that series).
     */
    fun resolveEntitiesForBook(
        workspace: AuthorStudioWorkspace,
        book: BookProjectRecord,
    ): List<StoryBibleEntity> {
        val seriesBookIds = booksInSameSeries(workspace, book).map { it.id }.toSet()
        return workspace.entities.filter { entity ->
            entity.bookId == book.id || (entity.seriesScope && entity.bookId in seriesBookIds)
        }
    }

    /**
     * Resolves all Timeline events visible for [book] (own events + shared series events).
     */
    fun resolveTimelineForBook(
        workspace: AuthorStudioWorkspace,
        book: BookProjectRecord,
    ): List<StoryTimelineEvent> {
        val seriesBookIds = booksInSameSeries(workspace, book).map { it.id }.toSet()
        return workspace.timelineEvents.filter { ev ->
            ev.bookId == book.id || (ev.seriesScope && ev.bookId in seriesBookIds)
        }
    }

    // ==================== 2. DUAL TIMELINE & AUTO CHARACTER AGE (AEON TIMELINE) ====================

    fun sortTimeline(
        events: List<StoryTimelineEvent>,
        mode: TimelineSortMode,
    ): List<StoryTimelineEvent> = when (mode) {
        TimelineSortMode.CHRONOLOGICAL -> events.sortedWith(
            compareBy<StoryTimelineEvent>(
                { it.chronologicalYear == null }, // Dated events first
                { it.chronologicalYear ?: Int.MAX_VALUE },
                { it.chronologicalMonth.coerceIn(1, 12) },
                { it.orderIndex },
                { it.id },
            ),
        )
        TimelineSortMode.NARRATIVE -> events.sortedWith(
            compareBy<StoryTimelineEvent>(
                { it.narrativeChapterIndex == null }, // Chapter-anchored events first
                { it.narrativeChapterIndex ?: Int.MAX_VALUE },
                { it.orderIndex },
                { it.chronologicalYear ?: Int.MAX_VALUE },
                { it.id },
            ),
        )
    }

    fun computeCharacterAgeAtYear(
        character: StoryBibleEntity,
        eventYear: Int?,
    ): CharacterAgeAtEvent {
        if (eventYear == null) {
            return CharacterAgeAtEvent(
                entityId = character.id,
                characterName = character.name,
                ageYears = null,
                status = CharacterAgeStatus.UNKNOWN_BIRTH,
            )
        }
        val birth = character.birthYear
        val death = character.deathYear
        if (birth == null) {
            val status = if (death != null && eventYear > death) {
                CharacterAgeStatus.DECEASED
            } else {
                CharacterAgeStatus.UNKNOWN_BIRTH
            }
            return CharacterAgeAtEvent(
                entityId = character.id,
                characterName = character.name,
                ageYears = null,
                status = status,
            )
        }
        val age = eventYear - birth
        val status = when {
            age < 0 -> CharacterAgeStatus.NOT_BORN_YET
            death != null && eventYear > death -> CharacterAgeStatus.DECEASED
            else -> CharacterAgeStatus.ALIVE
        }
        return CharacterAgeAtEvent(
            entityId = character.id,
            characterName = character.name,
            ageYears = age,
            status = status,
        )
    }

    /**
     * Builds enriched timeline cards with auto-calculated character ages, flashback jump detection
     * (when narrative reading order goes backwards in chronological time), and impossible-date warnings.
     */
    fun buildTimelineViews(
        events: List<StoryTimelineEvent>,
        entities: List<StoryBibleEntity>,
        mode: TimelineSortMode,
    ): List<TimelineEventView> {
        val entityById = entities.associateBy { it.id }

        // Detect flashback jumps based on narrative reading order (only among chapter-anchored events)
        val narrativeOrdered = sortTimeline(events, TimelineSortMode.NARRATIVE)
        val flashbackEventIds = mutableSetOf<String>()
        var highestSeenYear: Int? = null
        for (ev in narrativeOrdered) {
            if (ev.narrativeChapterIndex == null) continue
            val y = ev.chronologicalYear ?: continue
            if (highestSeenYear != null && y < highestSeenYear) {
                flashbackEventIds += ev.id
            }
            if (highestSeenYear == null || y > highestSeenYear) {
                highestSeenYear = y
            }
        }

        val sorted = sortTimeline(events, mode)
        return sorted.map { ev ->
            val ages = ev.linkedCharacterIds.mapNotNull { cid ->
                val entity = entityById[cid] ?: return@mapNotNull null
                computeCharacterAgeAtYear(entity, ev.chronologicalYear)
            }
            val eventConflicts = mutableListOf<ChronologyConflict>()
            for (ageInfo in ages) {
                val entity = entityById[ageInfo.entityId] ?: continue
                when (ageInfo.status) {
                    CharacterAgeStatus.NOT_BORN_YET -> eventConflicts += ChronologyConflict(
                        kind = ChronologyConflictKind.APPEARS_BEFORE_BIRTH,
                        entityId = entity.id,
                        entityName = entity.name,
                        eventId = ev.id,
                        eventTitle = ev.title,
                        detail = "${entity.name}: سنة الحدث (${ev.chronologicalYear}) قبل سنة الميلاد (${entity.birthYear})",
                    )
                    CharacterAgeStatus.DECEASED -> eventConflicts += ChronologyConflict(
                        kind = ChronologyConflictKind.APPEARS_AFTER_DEATH,
                        entityId = entity.id,
                        entityName = entity.name,
                        eventId = ev.id,
                        eventTitle = ev.title,
                        detail = "${entity.name}: سنة الحدث (${ev.chronologicalYear}) بعد سنة الوفاة (${entity.deathYear})",
                    )
                    else -> Unit
                }
            }
            TimelineEventView(
                event = ev,
                characterAges = ages,
                isFlashbackJump = ev.id in flashbackEventIds,
                conflicts = eventConflicts,
            )
        }
    }

    /**
     * Full continuity audit across all characters & events for a book/series.
     */
    fun detectChronologyConflicts(
        events: List<StoryTimelineEvent>,
        entities: List<StoryBibleEntity>,
    ): List<ChronologyConflict> {
        val conflicts = mutableListOf<ChronologyConflict>()
        for (e in entities) {
            val birth = e.birthYear
            val death = e.deathYear
            if (e.kind == StoryEntityKind.CHARACTER && birth != null && death != null && death < birth) {
                conflicts += ChronologyConflict(
                    kind = ChronologyConflictKind.INVALID_CHARACTER_LIFESPAN,
                    entityId = e.id,
                    entityName = e.name,
                    eventId = null,
                    eventTitle = null,
                    detail = "${e.name}: سنة الوفاة ($death) أسبق من سنة الميلاد ($birth)",
                )
            }
        }
        val views = buildTimelineViews(events, entities, TimelineSortMode.CHRONOLOGICAL)
        views.forEach { conflicts.addAll(it.conflicts) }
        return conflicts
    }

    // ==================== 3. DEADLINE DAILY QUOTA PACER (ULYSSES) ====================

    fun currentUtcEpochDay(nowMs: Long = System.currentTimeMillis()): Long =
        Math.floorDiv(nowMs, 86_400_000L)

    /**
     * API 24-safe local calendar epoch day so deadlines and rest weekdays match the user's local midnight.
     */
    fun currentLocalEpochDay(nowMs: Long = System.currentTimeMillis()): Long {
        val local = Calendar.getInstance().apply { timeInMillis = nowMs }
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
        }
        return Math.floorDiv(utc.timeInMillis, 86_400_000L)
    }

    /**
     * API 24-safe UTC Gregorian parser for `YYYY-MM-DD`. Returns null on invalid date.
     */
    fun parseIsoDateToEpochDay(isoDate: String): Long? {
        val m = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})$""").matchEntire(isoDate.trim()) ?: return null
        val y = m.groupValues[1].toIntOrNull() ?: return null
        val mo = m.groupValues[2].toIntOrNull() ?: return null
        val d = m.groupValues[3].toIntOrNull() ?: return null
        if (y !in 1970..2150 || mo !in 1..12 || d !in 1..31) return null
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            isLenient = false
            clear()
            set(y, mo - 1, d, 0, 0, 0)
        }
        return runCatching {
            val ms = cal.timeInMillis
            Math.floorDiv(ms, 86_400_000L)
        }.getOrNull()
    }

    fun formatEpochDayIso(epochDay: Long): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            timeInMillis = epochDay * 86_400_000L
        }
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    /**
     * Returns `Calendar.DAY_OF_WEEK` (1=Sunday..7=Saturday) for a UTC epoch day.
     * Epoch day 0 (1970-01-01) was Thursday (`Calendar.THURSDAY == 5`).
     */
    fun dayOfWeekForEpochDay(epochDay: Long): Int {
        val mod = Math.floorMod(epochDay + 4L, 7L).toInt() // 0=Sun..6=Sat
        return mod + 1 // 1=Calendar.SUNDAY..7=Calendar.SATURDAY
    }

    /**
     * Computes dynamic daily word quota respecting [restWeekdays] (`Calendar.DAY_OF_WEEK` 1..7).
     * Counts writing days from [todayEpochDay] inclusive through [deadlineEpochDay] inclusive.
     */
    fun computeDeadlinePace(
        targetWordCount: Int,
        currentWordCount: Int,
        deadlineEpochDay: Long?,
        restWeekdays: List<Int> = emptyList(),
        todayEpochDay: Long = currentLocalEpochDay(),
    ): BookDeadlinePace {
        val safeTarget = targetWordCount.coerceAtLeast(1)
        val safeCurrent = currentWordCount.coerceAtLeast(0)
        val remaining = (safeTarget - safeCurrent).coerceAtLeast(0)
        val progress = (safeCurrent.toFloat() / safeTarget.toFloat()).coerceIn(0f, 1f)

        if (remaining == 0) {
            return BookDeadlinePace(
                targetWordCount = safeTarget,
                currentWordCount = safeCurrent,
                remainingWords = 0,
                progressRatio = 1f,
                deadlineEpochDay = deadlineEpochDay,
                todayEpochDay = todayEpochDay,
                calendarDaysRemaining = deadlineEpochDay?.let { (it - todayEpochDay).toInt().coerceAtLeast(0) } ?: 0,
                writingDaysRemaining = 0,
                requiredWordsPerWritingDay = 0,
                status = DeadlinePaceStatus.COMPLETED,
            )
        }

        if (deadlineEpochDay == null) {
            return BookDeadlinePace(
                targetWordCount = safeTarget,
                currentWordCount = safeCurrent,
                remainingWords = remaining,
                progressRatio = progress,
                deadlineEpochDay = null,
                todayEpochDay = todayEpochDay,
                calendarDaysRemaining = 0,
                writingDaysRemaining = 0,
                requiredWordsPerWritingDay = 0,
                status = DeadlinePaceStatus.NO_DEADLINE,
            )
        }

        val deltaDays = (deadlineEpochDay - todayEpochDay).toInt()
        if (deltaDays < 0) {
            return BookDeadlinePace(
                targetWordCount = safeTarget,
                currentWordCount = safeCurrent,
                remainingWords = remaining,
                progressRatio = progress,
                deadlineEpochDay = deadlineEpochDay,
                todayEpochDay = todayEpochDay,
                calendarDaysRemaining = deltaDays,
                writingDaysRemaining = 0,
                requiredWordsPerWritingDay = remaining,
                status = DeadlinePaceStatus.OVERDUE,
            )
        }

        val restSet = restWeekdays.filter { it in 1..7 }.toSet()
        // Exact O(1) inclusive count over [todayEpochDay .. deadlineEpochDay] without arbitrary 10-year cap
        val totalDaysLong = (deadlineEpochDay - todayEpochDay) + 1L
        val fullWeeks = totalDaysLong / 7L
        val remainder = (totalDaysLong % 7L).toInt()
        var remWriting = 0
        for (offset in 0 until remainder) {
            val dow = dayOfWeekForEpochDay(todayEpochDay + offset)
            if (dow !in restSet) remWriting++
        }
        val writingDaysLong = fullWeeks * (7 - restSet.size).toLong() + remWriting.toLong()
        val writingDays = writingDaysLong.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        val requiredPerDay = if (writingDays <= 0) {
            remaining
        } else {
            ceil(remaining.toDouble() / writingDays.toDouble()).toInt()
        }
        val paceStatus = if (writingDays <= 0 || requiredPerDay > 2_500) {
            DeadlinePaceStatus.BEHIND
        } else {
            DeadlinePaceStatus.ON_TRACK
        }

        return BookDeadlinePace(
            targetWordCount = safeTarget,
            currentWordCount = safeCurrent,
            remainingWords = remaining,
            progressRatio = progress,
            deadlineEpochDay = deadlineEpochDay,
            todayEpochDay = todayEpochDay,
            calendarDaysRemaining = deltaDays,
            writingDaysRemaining = writingDays,
            requiredWordsPerWritingDay = requiredPerDay,
            status = paceStatus,
        )
    }

    // ==================== 4. CORKBOARD CARD REORDERING (SCRIVENER) ====================

    fun moveChapter(
        chapters: List<BookChapterRef>,
        fromIndex: Int,
        toIndex: Int,
    ): List<BookChapterRef> {
        if (chapters.size < 2 || fromIndex !in chapters.indices || toIndex !in chapters.indices || fromIndex == toIndex) {
            return chapters
        }
        val mutable = chapters.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        return mutable.mapIndexed { idx, ch -> ch.copy(orderIndex = idx) }
    }
}
