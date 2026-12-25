package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import com.moryjin.moriyumi.core.model.DiagramDocument
import com.moryjin.moriyumi.core.model.DiagramEdge
import com.moryjin.moriyumi.core.model.DiagramNode
import com.moryjin.moriyumi.core.model.DiagramNodeShape
import com.moryjin.moriyumi.core.model.IdeaTreeBranchNode
import com.moryjin.moriyumi.core.model.IdeaTreeRewardTier
import com.moryjin.moriyumi.core.model.IdeaTreeStage
import com.moryjin.moriyumi.core.model.IdeaTreeStatus
import com.moryjin.moriyumi.core.model.IdeaTreeVisualStyle
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Pure-Kotlin Seed-to-Bloom Idea Tree Growth Engine (Moriyumi v5.0):
 * Enforces organic progression:
 *   Seed (write core idea) -> Sapling (stops & requires >=2 branches!) -> Young Tree -> Blooming Tree
 *   with strict substantive word-count validation (500–1,000+ words) for completion rewards.
 */
object IdeaTreeGrowthEngine {
    const val SEED_TO_SAPLING_WORDS = 120
    const val MIN_PRIMARY_BRANCHES = 2
    const val MIN_WORDS_PER_BRANCH = 45
    const val DEFAULT_GOAL_SILVER = 500
    const val GOAL_GOLD = 1000

    val BOTANICAL_REWARD_STICKER_IDS: List<String> = listOf(
        "st_tree_01",
        "st_tree_02",
        "st_tree_03",
        "st_tree_04",
        "st_tree_05",
    )

    /**
     * Combines all user-authored text inside a tree note (content + checklist items +
     * explicit title when not already duplicated on the first line of content).
     */
    fun extractNoteText(note: NoteItem): String {
        if (note.isSecretLocked || note.isLockedContentUnavailable) return ""
        val contentTrim = note.content.trim()
        val titleTrim = note.title.trim()
        val firstContentLine = contentTrim
            .lineSequence()
            .map { it.trim().trimStart('#', '>', '-', '*', ' ', '\t') }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        val includeTitle = titleTrim.isNotEmpty() &&
            contentTrim.isEmpty() &&
            !titleTrim.equals(firstContentLine, ignoreCase = true)
        val checklistText = note.checklistItems
            .asSequence()
            .map { it.text.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
        return buildList {
            if (includeTitle) add(titleTrim)
            if (contentTrim.isNotEmpty()) add(contentTrim)
            if (checklistText.isNotEmpty()) add(checklistText)
        }.joinToString("\n")
    }

    /**
     * Counts actual visible characters authored in the note (matches real character length).
     */
    fun countActualCharacters(text: String): Int = text.trim().length

    /**
     * Counts all real words (including 1-character words like Arabic "و" / English "a", "I"
     * and CJK ideographs) while still dampening obvious copy-paste spam repetition
     * (>70% of >=25 words repeating <=2 tokens).
     */
    fun countSubstantiveWords(text: String): Int {
        val cleaned = text
            .replace(Regex("""[#*_`>\[\]()!.,،؛:؟"'«»\-—/\\]+"""), " ")
            .trim()
        if (cleaned.isEmpty()) return 0

        val rawTokens = cleaned
            .split(Regex("""\s+"""))
            .filter { tok -> tok.any { ch -> ch.isLetterOrDigit() } }
        if (rawTokens.isEmpty()) return 0

        // Expand CJK ideograph runs into individual word units while keeping alphabetic words intact
        val tokens = mutableListOf<String>()
        for (tok in rawTokens) {
            val hasCjk = tok.any { isCjkChar(it) }
            if (!hasCjk) {
                tokens.add(tok)
            } else {
                val buf = StringBuilder()
                for (ch in tok) {
                    if (isCjkChar(ch)) {
                        if (buf.isNotEmpty()) {
                            tokens.add(buf.toString())
                            buf.clear()
                        }
                        tokens.add(ch.toString())
                    } else if (ch.isLetterOrDigit()) {
                        buf.append(ch)
                    }
                }
                if (buf.isNotEmpty()) tokens.add(buf.toString())
            }
        }
        if (tokens.isEmpty()) return 0
        if (tokens.size < 25) return tokens.size
        val freq = mutableMapOf<String, Int>()
        tokens.forEach { t ->
            val key = t.lowercase()
            freq[key] = (freq[key] ?: 0) + 1
        }
        val topTwoCount = freq.values.sortedDescending().take(2).sum()
        val spamRatio = topTwoCount.toFloat() / tokens.size.toFloat()
        return if (spamRatio > 0.70f) {
            (freq.size * 3).coerceAtMost(tokens.size)
        } else {
            tokens.size
        }
    }

    private fun isCjkChar(ch: Char): Boolean {
        val code = ch.code
        return code in 0x4E00..0x9FFF ||
            code in 0x3400..0x4DBF ||
            code in 0x3040..0x30FF ||
            code in 0xAC00..0xD7AF
    }

    fun evaluateAllTrees(
        allNotes: List<NoteItem>,
        claimedTreeIds: Set<String>,
        nowMs: Long = System.currentTimeMillis(),
    ): List<IdeaTreeStatus> {
        val active = allNotes.filter {
            !it.isTrashed &&
                !it.isSecretLocked &&
                (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs &&
                !it.treeId.isNullOrBlank()
        }
        val grouped = active.groupBy { it.treeId!! }
        return grouped.mapNotNull { (tid, members) ->
            evaluateTree(tid, members, claimedTreeIds, nowMs)
        }.sortedByDescending { it.totalSubstantiveWords }
    }

    fun evaluateTree(
        treeId: String,
        treeNotes: List<NoteItem>,
        claimedTreeIds: Set<String>,
        nowMs: Long = System.currentTimeMillis(),
    ): IdeaTreeStatus? {
        val members = treeNotes.filter {
            !it.isTrashed &&
                !it.isSecretLocked &&
                (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs &&
                it.treeId == treeId
        }
        if (members.isEmpty()) return null
        val root = members.firstOrNull { it.parentNoteId == null } ?: members.minByOrNull { it.createdAtMs } ?: return null
        val goal = root.treeWordGoal.coerceIn(DEFAULT_GOAL_SILVER, GOAL_GOLD)

        // Compute BFS depth from root
        val byParent = members.groupBy { it.parentNoteId }
        val depthMap = mutableMapOf<String, Int>()
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(root.id to 0)
        depthMap[root.id] = 0
        while (queue.isNotEmpty()) {
            val (curId, d) = queue.removeFirst()
            byParent[curId].orEmpty().forEach { child ->
                if (child.id !in depthMap) {
                    depthMap[child.id] = d + 1
                    queue.add(child.id to (d + 1))
                }
            }
        }
        // Any orphaned node in the tree attaches to depth 1 and re-parents cleanly to root
        val memberIds = members.map { it.id }.toSet()
        members.forEach { m -> if (m.id !in depthMap) depthMap[m.id] = 1 }

        val branchNodes = members.map { n ->
            val nodeText = extractNoteText(n)
            val safeParentId = if (n.id == root.id) {
                null
            } else {
                n.parentNoteId?.takeIf { it in memberIds } ?: root.id
            }
            IdeaTreeBranchNode(
                noteId = n.id,
                displayTitle = deriveDisplayTitle(n.title, n.content),
                parentNoteId = safeParentId,
                depth = depthMap[n.id] ?: 1,
                substantiveWords = countSubstantiveWords(nodeText),
                rawWords = n.wordCount,
                charCount = countActualCharacters(nodeText),
                slotIndex = n.treeNodeSlot,
                posX = n.treeNodePosX,
                posY = n.treeNodePosY,
                imageUri = n.treeNodeImageUri,
            )
        }.sortedWith(
            compareBy<IdeaTreeBranchNode> { it.depth }
                .thenBy { if (it.slotIndex >= 0) it.slotIndex else Int.MAX_VALUE }
                .thenByDescending { it.substantiveWords },
        )

        val rootWords = branchNodes.firstOrNull { it.noteId == root.id }?.substantiveWords ?: 0
        val primaryBranches = branchNodes.filter { it.depth == 1 }
        val qualifiedPrimary = primaryBranches.count { it.substantiveWords >= MIN_WORDS_PER_BRANCH }
        val subBranches = branchNodes.filter { it.depth >= 2 }
        val qualifiedSub = subBranches.count { it.substantiveWords >= MIN_WORDS_PER_BRANCH }
        val totalWords = branchNodes.sumOf { it.substantiveWords }
        val totalChars = branchNodes.sumOf { it.charCount }

        val isWellStructured = rootWords >= SEED_TO_SAPLING_WORDS &&
            qualifiedPrimary >= MIN_PRIMARY_BRANCHES &&
            (qualifiedSub >= 1 || qualifiedPrimary >= 3)

        val stage: IdeaTreeStage
        val rewardTier: IdeaTreeRewardTier
        val hint: String

        when {
            rootWords < SEED_TO_SAPLING_WORDS -> {
                stage = IdeaTreeStage.SEED
                rewardTier = IdeaTreeRewardTier.NONE
                val left = SEED_TO_SAPLING_WORDS - rootWords
                hint = trf("اكتب %1\$s كلمة إضافية في البذرة الأساسية لتنبت وتتحول إلى شتلة 🌿", left)
            }
            qualifiedPrimary < MIN_PRIMARY_BRANCHES -> {
                stage = IdeaTreeStage.SAPLING_NEEDS_BRANCHES
                rewardTier = IdeaTreeRewardTier.NONE
                val missing = MIN_PRIMARY_BRANCHES - qualifiedPrimary
                hint = trf("توقفت الشتلة عند حدها! فرّع منها %1\$s غصن رئيسي (%2\$s+ كلمة لكل غصن) لتنمو شجرة 🌳", missing, MIN_WORDS_PER_BRANCH)
            }
            !isWellStructured || totalWords < goal -> {
                stage = IdeaTreeStage.YOUNG_TREE
                rewardTier = IdeaTreeRewardTier.NONE
                val wordsLeft = (goal - totalWords).coerceAtLeast(0)
                hint = when {
                    qualifiedSub == 0 && qualifiedPrimary < 3 ->
                        trf("أضف غصناً ثانوياً متفرعاً (أو فرعاً رئيسياً ثالثاً بـ %1\$s+ كلمة) لتنسيق الشجرة", MIN_WORDS_PER_BRANCH)
                    wordsLeft > 0 ->
                        trf("تبقّى %1\$s كلمة حقيقية عبر فروع الشجرة لتزهر بالكامل وتستلم مكافأتك (%2\$s كلمة) 🌸", wordsLeft, goal)
                    else ->
                        tr("شجرتك جاهزة للإزهار الكامل!")
                }
            }
            totalWords >= GOAL_GOLD -> {
                stage = IdeaTreeStage.BLOOMING_GOLD
                rewardTier = IdeaTreeRewardTier.GOLD_1000
                hint = trf("شجرة ذهبية مكتملة ومنسّقة (%1\$s كلمة) — مؤهلة للمكافأة الأسطورية! 🏆", totalWords)
            }
            else -> {
                stage = IdeaTreeStage.BLOOMING_SILVER
                rewardTier = IdeaTreeRewardTier.SILVER_500
                hint = trf("شجرة مزهرة مكتملة (%1\$s كلمة) — استلم مكافأتك أو طوّرها إلى 1,000 كلمة للإزهار الذهبي 🌸", totalWords)
            }
        }

        val claimed = treeId in claimedTreeIds
        val progress = when (stage) {
            IdeaTreeStage.SEED -> (rootWords.toFloat() / SEED_TO_SAPLING_WORDS.toFloat()).coerceIn(0f, 1f) * 0.25f
            IdeaTreeStage.SAPLING_NEEDS_BRANCHES -> 0.25f + (qualifiedPrimary.toFloat() / MIN_PRIMARY_BRANCHES.toFloat()).coerceIn(0f, 1f) * 0.25f
            IdeaTreeStage.YOUNG_TREE -> 0.50f + (totalWords.toFloat() / goal.toFloat()).coerceIn(0f, 1f) * 0.48f
            IdeaTreeStage.BLOOMING_SILVER, IdeaTreeStage.BLOOMING_GOLD -> 1f
        }

        return IdeaTreeStatus(
            treeId = treeId,
            rootNoteId = root.id,
            rootTitle = deriveDisplayTitle(root.title, root.content),
            wordGoal = goal,
            stage = stage,
            visualStyle = IdeaTreeVisualStyle.fromStored(root.treeVisualStyle),
            rootImageUri = root.treeNodeImageUri,
            rootSubstantiveWords = rootWords,
            totalSubstantiveWords = totalWords,
            totalCharacters = totalChars,
            primaryBranchCount = primaryBranches.size,
            qualifiedPrimaryBranches = qualifiedPrimary,
            subBranchCount = subBranches.size,
            nodes = branchNodes,
            overallProgress = progress.coerceIn(0f, 1f),
            rewardTier = rewardTier,
            rewardAlreadyClaimed = claimed,
            canClaimReward = rewardTier != IdeaTreeRewardTier.NONE && !claimed,
            nextMilestoneHintAr = hint,
        )
    }

    fun pickRewardStickerId(completedCount: Int, isGold: Boolean): String {
        if (isGold) return BOTANICAL_REWARD_STICKER_IDS.last()
        val idx = completedCount.coerceAtLeast(0) % (BOTANICAL_REWARD_STICKER_IDS.size - 1)
        return BOTANICAL_REWARD_STICKER_IDS[idx]
    }
}

/**
 * Pure-Kotlin Flowchart & Diagram Studio Engine (Excalidraw / Obsidian Canvas style).
 */
object MoriyumiDiagramEngine {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun createStarterDiagram(title: String = tr("خطاطة جديدة")): DiagramDocument {
        val n1 = DiagramNode(id = "n1", label = tr("الفكرة الأساسية"), shape = DiagramNodeShape.START_END, x = 0f, y = -180f, colorHex = "#F2B84B")
        val n2 = DiagramNode(id = "n2", label = tr("التحليل والخطوة الأولى"), shape = DiagramNodeShape.PROCESS, x = -150f, y = 20f, colorHex = "#5CD6C0")
        val n3 = DiagramNode(id = "n3", label = tr("قرار محوري؟"), shape = DiagramNodeShape.DECISION, x = 150f, y = 20f, colorHex = "#A882FF")
        val n4 = DiagramNode(id = "n4", label = tr("النتيجة النهائية"), shape = DiagramNodeShape.START_END, x = 0f, y = 220f, colorHex = "#34D399")
        return DiagramDocument(
            id = UUID.randomUUID().toString(),
            title = title.trim().ifBlank { tr("خطاطة جديدة") },
            nodes = listOf(n1, n2, n3, n4),
            edges = listOf(
                DiagramEdge(id = "e1", fromNodeId = "n1", toNodeId = "n2", label = tr("مسار أ")),
                DiagramEdge(id = "e2", fromNodeId = "n1", toNodeId = "n3", label = tr("مسار ب")),
                DiagramEdge(id = "e3", fromNodeId = "n2", toNodeId = "n4"),
                DiagramEdge(id = "e4", fromNodeId = "n3", toNodeId = "n4", label = tr("نعم")),
            ),
        )
    }

    fun addNode(
        doc: DiagramDocument,
        label: String,
        shape: DiagramNodeShape,
        x: Float,
        y: Float,
        colorHex: String,
        linkedNoteId: String? = null,
    ): DiagramDocument {
        val node = DiagramNode(
            id = UUID.randomUUID().toString().take(8),
            label = label.trim().ifBlank { tr(shape.labelAr) },
            shape = shape,
            x = snap(x),
            y = snap(y),
            colorHex = colorHex,
            linkedNoteId = linkedNoteId,
        )
        return doc.copy(nodes = doc.nodes + node, updatedAtMs = System.currentTimeMillis())
    }

    fun moveNode(doc: DiagramDocument, nodeId: String, newX: Float, newY: Float, snapToGrid: Boolean = false): DiagramDocument {
        val fx = if (snapToGrid) snap(newX) else newX
        val fy = if (snapToGrid) snap(newY) else newY
        return doc.copy(
            nodes = doc.nodes.map { if (it.id == nodeId) it.copy(x = fx, y = fy) else it },
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    fun connectNodes(doc: DiagramDocument, fromId: String, toId: String, label: String = ""): DiagramDocument {
        if (fromId == toId) return doc
        if (doc.nodes.none { it.id == fromId } || doc.nodes.none { it.id == toId }) return doc
        if (doc.edges.any { it.fromNodeId == fromId && it.toNodeId == toId }) return doc
        val edge = DiagramEdge(
            id = UUID.randomUUID().toString().take(8),
            fromNodeId = fromId,
            toNodeId = toId,
            label = label.trim(),
        )
        return doc.copy(edges = doc.edges + edge, updatedAtMs = System.currentTimeMillis())
    }

    fun deleteNode(doc: DiagramDocument, nodeId: String): DiagramDocument = doc.copy(
        nodes = doc.nodes.filterNot { it.id == nodeId },
        edges = doc.edges.filterNot { it.fromNodeId == nodeId || it.toNodeId == nodeId },
        updatedAtMs = System.currentTimeMillis(),
    )

    fun serializeNodes(nodes: List<DiagramNode>): String = json.encodeToString(nodes)
    fun serializeEdges(edges: List<DiagramEdge>): String = json.encodeToString(edges)
    fun parseNodes(raw: String): List<DiagramNode> = runCatching { json.decodeFromString<List<DiagramNode>>(raw) }.getOrDefault(emptyList())
    fun parseEdges(raw: String): List<DiagramEdge> = runCatching { json.decodeFromString<List<DiagramEdge>>(raw) }.getOrDefault(emptyList())

    private fun snap(value: Float, grid: Float = 24f): Float = (value / grid).roundToInt() * grid
}
