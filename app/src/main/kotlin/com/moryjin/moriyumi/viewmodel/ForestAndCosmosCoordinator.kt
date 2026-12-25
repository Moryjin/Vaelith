package com.moryjin.moriyumi.viewmodel

import com.moryjin.moriyumi.core.model.tr

import android.content.Context
import com.moryjin.moriyumi.MoriyumiVisualWidgets
import com.moryjin.moriyumi.core.data.IdeaTreeGrowthEngine
import com.moryjin.moriyumi.core.database.MoriyumiStorage
import com.moryjin.moriyumi.core.model.CustomPlanetRecord
import com.moryjin.moriyumi.core.model.DefaultSolarSystem
import com.moryjin.moriyumi.core.model.GamificationState
import com.moryjin.moriyumi.core.model.IdeaTreeRewardTier
import com.moryjin.moriyumi.core.model.IdeaTreeStatus
import com.moryjin.moriyumi.core.model.IdeaTreeVisualStyle
import com.moryjin.moriyumi.core.model.MORIYUMI_STICKERS_POOL
import com.moryjin.moriyumi.core.model.MoriyumiSettings
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.StickerDef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Isolated coordinator for the Idea Forest multi-tree studio and
 * 3D Solar System custom planets & celestial note placement.
 */
internal class ForestAndCosmosCoordinator(
    private val appContext: Context,
    private val storage: MoriyumiStorage,
    private val scope: CoroutineScope,
    private val activeNotesFlow: StateFlow<List<NoteItem>>,
    private val settingsFlow: StateFlow<MoriyumiSettings>,
    private val gamificationFlow: StateFlow<GamificationState>,
    private val selectedFolderFilterFlow: StateFlow<String?>,
    private val onOpenTab: (String) -> Unit,
    private val onStickerUnlocked: (StickerDef) -> Unit,
    private val onRefreshStickyWidget: () -> Unit,
) {
    suspend fun plantSeedIdea(
        title: String,
        wordGoal: Int = IdeaTreeGrowthEngine.DEFAULT_GOAL_SILVER,
        visualStyle: IdeaTreeVisualStyle = IdeaTreeVisualStyle.ORGANIC_TREE,
    ): String {
        val id = "seed-${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        val cleanTitle = title.trim().ifBlank { tr("بذرة فكرة جديدة") }
        val note = NoteItem(
            id = id,
            title = cleanTitle,
            content = "",
            folderId = selectedFolderFilterFlow.value,
            treeId = id,
            parentNoteId = null,
            treeWordGoal = wordGoal.coerceIn(500, 1000),
            treeVisualStyle = visualStyle.name,
            createdAtMs = now,
            updatedAtMs = now,
        )
        storage.saveNote(note)
        onOpenTab(id)
        return id
    }

    fun convertNoteToSeedTree(
        note: NoteItem,
        wordGoal: Int = IdeaTreeGrowthEngine.DEFAULT_GOAL_SILVER,
        visualStyle: IdeaTreeVisualStyle = IdeaTreeVisualStyle.ORGANIC_TREE,
    ) {
        scope.launch {
            if (!note.treeId.isNullOrBlank() || note.isSecretLocked || note.isLockedContentUnavailable) return@launch
            storage.saveNote(
                note.copy(
                    treeId = note.id,
                    parentNoteId = null,
                    treeWordGoal = wordGoal.coerceIn(500, 1000),
                    treeVisualStyle = visualStyle.name,
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun growBranchNote(
        parentNote: NoteItem,
        branchTitle: String,
        slotIndex: Int = -1,
    ): String {
        val tid = parentNote.treeId ?: parentNote.id
        if (parentNote.treeId == null) {
            storage.saveNote(parentNote.copy(treeId = tid, parentNoteId = null))
        }
        val cleanTitle = branchTitle.trim().ifBlank { tr("غصن فكرة جديد") }
        val branchId = "branch-${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        val branchNote = NoteItem(
            id = branchId,
            title = cleanTitle,
            content = "",
            folderId = parentNote.folderId,
            treeId = tid,
            parentNoteId = parentNote.id,
            treeWordGoal = parentNote.treeWordGoal,
            treeVisualStyle = parentNote.treeVisualStyle,
            treeNodeSlot = slotIndex,
            createdAtMs = now,
            updatedAtMs = now,
        )
        storage.saveNote(branchNote)
        onOpenTab(branchId)
        return branchId
    }

    fun attachExistingNoteToTree(
        note: NoteItem,
        treeId: String,
        parentNoteId: String,
        slotIndex: Int = -1,
    ) {
        scope.launch {
            if (note.id == parentNoteId) return@launch
            storage.saveNote(
                note.copy(
                    treeId = treeId,
                    parentNoteId = parentNoteId,
                    treeNodeSlot = slotIndex,
                    treeNodePosX = null,
                    treeNodePosY = null,
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    fun updateTreeVisualStyle(treeId: String, style: IdeaTreeVisualStyle) {
        scope.launch {
            val now = System.currentTimeMillis()
            val members = activeNotesFlow.value.filter {
                !it.isTrashed &&
                    !it.isSecretLocked &&
                    !it.isLockedContentUnavailable &&
                    (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= now &&
                    it.treeId == treeId
            }
            val root = members.firstOrNull { it.parentNoteId == null } ?: members.firstOrNull() ?: return@launch
            val updatedRoot = root.copy(treeVisualStyle = style.name, updatedAtMs = now)
            runCatching { storage.saveNote(updatedRoot) }.onFailure { return@launch }
            val refreshedNotes = activeNotesFlow.value.map { if (it.id == updatedRoot.id) updatedRoot else it }
            MoriyumiVisualWidgets.refreshAll(
                appContext,
                refreshedNotes,
                gamificationFlow.value.completedTreeIds.toSet(),
                gamificationFlow.value.currentStreak,
                appLockEnabled = settingsFlow.value.securityEnabled,
            )
        }
    }

    fun updateTreeNodePlacement(
        noteId: String,
        newParentNoteId: String?,
        slotIndex: Int = -1,
        posX: Float? = null,
        posY: Float? = null,
    ) {
        scope.launch {
            val current = storage.getNoteById(noteId) ?: return@launch
            if (newParentNoteId == noteId) return@launch
            storage.saveNote(
                current.copy(
                    parentNoteId = newParentNoteId,
                    treeNodeSlot = slotIndex,
                    treeNodePosX = posX?.coerceIn(0.06f, 0.94f),
                    treeNodePosY = posY?.coerceIn(0.08f, 0.92f),
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    fun updateTreeNodeImage(noteId: String, imageUri: String?) {
        scope.launch {
            val current = storage.getNoteById(noteId) ?: return@launch
            storage.saveNote(current.copy(treeNodeImageUri = imageUri, updatedAtMs = System.currentTimeMillis()))
        }
    }

    fun removeNoteFromTree(noteId: String) {
        scope.launch {
            val current = storage.getNoteById(noteId) ?: return@launch
            if (current.parentNoteId == null) return@launch
            val now = System.currentTimeMillis()
            val fallbackParentId = current.parentNoteId
            // Re-parent direct children so detaching an intermediate node does not orphan its subtree
            val children = activeNotesFlow.value.filter {
                it.treeId == current.treeId && it.parentNoteId == noteId && !it.isSecretLocked
            }
            for (child in children) {
                val latestChild = storage.getNoteById(child.id) ?: child
                if (!latestChild.isSecretLocked && !latestChild.isLockedContentUnavailable) {
                    runCatching {
                        storage.saveNote(latestChild.copy(parentNoteId = fallbackParentId, updatedAtMs = now))
                    }
                }
            }
            runCatching {
                storage.saveNote(
                    current.copy(
                        treeId = null,
                        parentNoteId = null,
                        treeNodeSlot = -1,
                        treeNodePosX = null,
                        treeNodePosY = null,
                        updatedAtMs = now,
                    ),
                )
            }
        }
    }

    suspend fun claimIdeaTreeReward(status: IdeaTreeStatus): StickerDef? {
        if (!status.canClaimReward) return null
        var awardedSticker: StickerDef? = null
        storage.updateGamification { cur ->
            if (status.treeId in cur.completedTreeIds) return@updateGamification cur
            val isGold = status.rewardTier == IdeaTreeRewardTier.GOLD_1000
            val stickerId = IdeaTreeGrowthEngine.pickRewardStickerId(cur.completedTreeIds.size, isGold)
            awardedSticker = MORIYUMI_STICKERS_POOL.firstOrNull { it.id == stickerId }
            val nextStickers = if (stickerId in cur.unlockedStickerIds) cur.unlockedStickerIds else cur.unlockedStickerIds + stickerId
            cur.copy(
                totalXp = cur.totalXp + status.rewardTier.xpBonus,
                unlockedStickerIds = nextStickers,
                completedTreeIds = cur.completedTreeIds + status.treeId,
            )
        }
        awardedSticker?.let(onStickerUnlocked)
        return awardedSticker
    }

    suspend fun createNoteForCelestialLocation(
        title: String = "",
        planetId: String = DefaultSolarSystem.EARTH_ID,
        moonId: String? = null,
        countryCode: String? = null,
        geoLat: Float? = null,
        geoLon: Float? = null,
    ): String {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val note = NoteItem(
            id = id,
            title = title,
            content = "",
            planetId = planetId.ifBlank { DefaultSolarSystem.EARTH_ID },
            moonId = moonId,
            countryCode = countryCode,
            geoLat = geoLat,
            geoLon = geoLon,
            createdAtMs = now,
            updatedAtMs = now,
        )
        storage.saveNote(note)
        onRefreshStickyWidget()
        return id
    }

    fun moveNoteToCelestialBody(
        noteId: String,
        planetId: String,
        moonId: String? = null,
        countryCode: String? = null,
        geoLat: Float? = null,
        geoLon: Float? = null,
    ) {
        scope.launch {
            val cur = storage.getNoteById(noteId) ?: return@launch
            if (cur.isSecretLocked || cur.isLockedContentUnavailable) return@launch
            runCatching {
                storage.saveNote(
                    cur.copy(
                        planetId = planetId.ifBlank { DefaultSolarSystem.EARTH_ID },
                        moonId = moonId,
                        countryCode = if (planetId == DefaultSolarSystem.EARTH_ID && moonId == null) countryCode else null,
                        geoLat = geoLat,
                        geoLon = geoLon,
                        updatedAtMs = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    fun saveCustomPlanet(record: CustomPlanetRecord) {
        scope.launch { storage.saveCustomPlanet(record) }
    }

    fun resizePlanet(planetId: String, radiusScale: Float) {
        scope.launch {
            val clamped = radiusScale.coerceIn(0.5f, 2.2f)
            val existing = storage.getAllCustomPlanetsOnce().firstOrNull { it.id == planetId }
            if (existing != null) {
                storage.saveCustomPlanet(existing.copy(radiusScale = clamped))
            } else {
                val base = DefaultSolarSystem.PLANETS.firstOrNull { it.id == planetId } ?: return@launch
                storage.saveCustomPlanet(
                    CustomPlanetRecord(
                        id = base.id,
                        nameAr = base.nameAr,
                        subtitleAr = base.subtitleAr,
                        primaryColorHex = base.primaryColorHex,
                        accentColorHex = base.accentColorHex,
                        atmosphereHex = base.atmosphereHex,
                        radiusScale = clamped,
                        orbitDistance = base.orbitDistance,
                        eccentricity = base.eccentricity,
                        hasRings = base.hasRings,
                        moons = base.moons,
                        isOverrideForDefault = true,
                    ),
                )
            }
        }
    }

    fun deleteCustomPlanet(planetId: String) {
        scope.launch { storage.deleteCustomPlanet(planetId) }
    }
}
