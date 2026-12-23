package com.moryjin.moriyumi

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.widget.RemoteViews
import com.moryjin.moriyumi.core.data.IdeaTreeGrowthEngine
import com.moryjin.moriyumi.core.data.MoriyumiKnowledgeEngine
import com.moryjin.moriyumi.core.model.IdeaTreeVisualStyle
import com.moryjin.moriyumi.core.model.NoteItem
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val VISUAL_WIDGET_PREFS = "moriyumi_visual_widgets_v6"

/**
 * Moriyumi v6.0 «ريماي» — Living Idea Tree Home Screen Widget.
 * Renders the user's active tree in its chosen visual style (Organic Tree, Pie, Inverted Pyramid, 3D Sphere)
 * onto a crisp high-DPI Bitmap and launches straight into the Idea Forest tab on tap.
 */
class MoriyumiTreeWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.applyLocale(
            context,
            com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.readSavedLanguageTag(context),
        )
        val prefs = context.getSharedPreferences(VISUAL_WIDGET_PREFS, Context.MODE_PRIVATE)
        val isLocked = prefs.getBoolean(KEY_APP_LOCKED, false)
        val treeTitle = if (isLocked) tr(WidgetRedactor.LOCKED_WIDGET_TITLE) else (prefs.getString(KEY_TREE_TITLE, tr("غابة الأفكار")) ?: tr("غابة الأفكار"))
        val treeStage = if (isLocked) tr(WidgetRedactor.LOCKED_WIDGET_BADGE) else (prefs.getString(KEY_TREE_STAGE, tr("🌱 بذرة")) ?: tr("🌱 بذرة"))
        val treeWords = if (isLocked) 0 else prefs.getInt(KEY_TREE_WORDS, 0)
        val treeGoal = prefs.getInt(KEY_TREE_GOAL, 500)
        val treeNodes = if (isLocked) 1 else prefs.getInt(KEY_TREE_NODES, 1)
        val treeCount = if (isLocked) 0 else prefs.getInt(KEY_TREE_COUNT, 0)
        val style = IdeaTreeVisualStyle.fromStored(prefs.getString(KEY_TREE_STYLE, IdeaTreeVisualStyle.ORGANIC_TREE.name))
        val progress = (treeWords.toFloat() / treeGoal.coerceAtLeast(1).toFloat()).coerceIn(0.12f, 1f)

        val bmp = MoriyumiVisualWidgetRenderer.renderTreeBitmap(
            width = 460,
            height = 280,
            style = style,
            nodeCount = treeNodes.coerceIn(1, 14),
            progress = progress,
        )
        try {
            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_moriyumi_tree)
                views.setTextViewText(R.id.widget_tree_title, treeTitle)
                views.setTextViewText(R.id.widget_tree_badge, treeStage)
                views.setTextViewText(
                    R.id.widget_tree_subtitle,
                    when {
                        isLocked -> tr(WidgetRedactor.LOCKED_WIDGET_BODY)
                        treeCount > 0 -> trf("%1\$s / %2\$s كلمة · %3\$s عقدة · %4\$s شجرة", treeWords, treeGoal, treeNodes, treeCount)
                        else -> tr("ازرع أول شجرة فكرة في فاليث")
                    },
                )
                views.setImageViewBitmap(R.id.widget_tree_canvas_img, bmp)

                val openIntent = Intent(context, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_OPEN_FOREST
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pending = PendingIntent.getActivity(
                    context,
                    201,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                views.setOnClickPendingIntent(R.id.widget_tree_root, pending)
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    companion object {
        const val KEY_TREE_TITLE = "tree_title"
        const val KEY_TREE_STAGE = "tree_stage"
        const val KEY_TREE_WORDS = "tree_words"
        const val KEY_TREE_GOAL = "tree_goal"
        const val KEY_TREE_NODES = "tree_nodes"
        const val KEY_TREE_COUNT = "tree_count"
        const val KEY_TREE_STYLE = "tree_style"
        const val KEY_APP_LOCKED = "app_locked"
    }
}

/**
 * Moriyumi v6.0 «ريماي» — 3D Knowledge Planet Home Screen Widget.
 * Renders the glowing holographic Knowledge Globe with live note coordinates & orbital links
 * and launches straight into the 3D Planet tab on tap.
 */
class MoriyumiPlanetWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.applyLocale(
            context,
            com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.readSavedLanguageTag(context),
        )
        val prefs = context.getSharedPreferences(VISUAL_WIDGET_PREFS, Context.MODE_PRIVATE)
        val isLocked = prefs.getBoolean(MoriyumiTreeWidget.KEY_APP_LOCKED, false)
        val noteCount = if (isLocked) 0 else prefs.getInt(KEY_PLANET_NODES, 0)
        val linkCount = if (isLocked) 0 else prefs.getInt(KEY_PLANET_LINKS, 0)

        val bmp = MoriyumiVisualWidgetRenderer.renderPlanetBitmap(
            width = 460,
            height = 280,
            nodeCount = noteCount.coerceIn(1, 24),
            linkCount = linkCount.coerceIn(0, 18),
        )
        try {
            val badgeTag = if (isLocked) {
                tr(WidgetRedactor.LOCKED_WIDGET_BADGE)
            } else {
                com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.BRAND_NAME
            }
            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_moriyumi_planet)
                views.setTextViewText(R.id.widget_planet_title, tr("كوكب المعرفة 3D"))
                views.setTextViewText(R.id.widget_planet_badge, badgeTag)
                views.setTextViewText(
                    R.id.widget_planet_subtitle,
                    when {
                        isLocked -> tr(WidgetRedactor.LOCKED_WIDGET_BODY)
                        noteCount > 0 -> trf("%1\$s عقدة معرفية · %2\$s رابط متشابك", noteCount, linkCount)
                        else -> tr("ابدأ التدوين لتضيء خريطتك المعرفية")
                    },
                )
                views.setImageViewBitmap(R.id.widget_planet_canvas_img, bmp)

                val openIntent = Intent(context, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_OPEN_GRAPH
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pending = PendingIntent.getActivity(
                    context,
                    202,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                views.setOnClickPendingIntent(R.id.widget_planet_root, pending)
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    companion object {
        const val KEY_PLANET_NODES = "planet_nodes"
        const val KEY_PLANET_LINKS = "planet_links"
    }
}

object MoriyumiVisualWidgets {
    fun refreshAll(
        context: Context,
        activeNotes: List<NoteItem>,
        claimedTreeIds: Set<String>,
        streakDays: Int,
        appLockEnabled: Boolean = false,
    ) {
        runCatching {
            val prefsEditor = context.getSharedPreferences(VISUAL_WIDGET_PREFS, Context.MODE_PRIVATE).edit()
            if (appLockEnabled) {
                prefsEditor.clear()
                    .putBoolean(MoriyumiTreeWidget.KEY_APP_LOCKED, true)
                    .apply()
                MoriyumiQuickNoteWidget.refreshAll(context, 0, 0, appLockEnabled = true)
                MoriyumiStickyNoteWidget.refreshFromNotes(context, emptyList(), appLockEnabled = true)
                broadcastUpdate(context, MoriyumiTreeWidget::class.java)
                broadcastUpdate(context, MoriyumiPlanetWidget::class.java)
                return
            }
            val nowMs = System.currentTimeMillis()
            val publicNotes = activeNotes.filter {
                !it.isTrashed &&
                    !it.isSecretLocked &&
                    (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
            }
            val trees = IdeaTreeGrowthEngine.evaluateAllTrees(publicNotes, claimedTreeIds)
            val leadTree = trees.firstOrNull()
            val totalLinks = publicNotes.sumOf { MoriyumiKnowledgeEngine.extractWikiLinks(it.content).size }

            prefsEditor
                .putBoolean(MoriyumiTreeWidget.KEY_APP_LOCKED, false)
                .putString(MoriyumiTreeWidget.KEY_TREE_TITLE, leadTree?.rootTitle ?: tr("غابة الأفكار"))
                .putString(MoriyumiTreeWidget.KEY_TREE_STAGE, leadTree?.stage?.badgeAr?.let { tr(it) } ?: tr("🌱 بذرة"))
                .putInt(MoriyumiTreeWidget.KEY_TREE_WORDS, leadTree?.totalSubstantiveWords ?: 0)
                .putInt(MoriyumiTreeWidget.KEY_TREE_GOAL, leadTree?.wordGoal ?: 500)
                .putInt(MoriyumiTreeWidget.KEY_TREE_NODES, leadTree?.nodes?.size ?: 1)
                .putInt(MoriyumiTreeWidget.KEY_TREE_COUNT, trees.size)
                .putString(MoriyumiTreeWidget.KEY_TREE_STYLE, (leadTree?.visualStyle ?: IdeaTreeVisualStyle.ORGANIC_TREE).name)
                .putInt(MoriyumiPlanetWidget.KEY_PLANET_NODES, publicNotes.size)
                .putInt(MoriyumiPlanetWidget.KEY_PLANET_LINKS, totalLinks)
                .apply()

            MoriyumiQuickNoteWidget.refreshAll(context, publicNotes.size, streakDays, appLockEnabled = false)
            MoriyumiStickyNoteWidget.refreshFromNotes(context, publicNotes, appLockEnabled = false)
            broadcastUpdate(context, MoriyumiTreeWidget::class.java)
            broadcastUpdate(context, MoriyumiPlanetWidget::class.java)
        }
    }

    private fun broadcastUpdate(context: Context, providerClass: Class<*>) {
        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, providerClass))
        if (ids.isNotEmpty()) {
            val intent = Intent(context, providerClass).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            context.sendBroadcast(intent)
        }
    }
}

object MoriyumiVisualWidgetRenderer {
    private val nodePalette = intArrayOf(
        Color.parseColor("#7BE3FF"),
        Color.parseColor("#F5C469"),
        Color.parseColor("#66E6B0"),
        Color.parseColor("#A882FF"),
        Color.parseColor("#FF8EA1"),
    )

    fun renderTreeBitmap(
        width: Int,
        height: Int,
        style: IdeaTreeVisualStyle,
        nodeCount: Int,
        progress: Float,
    ): Bitmap {
        if (style == IdeaTreeVisualStyle.SPHERE_3D) {
            return renderPlanetBitmap(width, height, nodeCount, (nodeCount - 1).coerceAtLeast(1))
        }
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = width / 2f
        val cy = height / 2f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        when (style) {
            IdeaTreeVisualStyle.SKILL_TREE_RPG -> {
                // RPG Skill Tree Constellation preview for Home Screen Widget
                val count = nodeCount.coerceIn(1, 8)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 3f
                p.color = Color.parseColor("#557BE3FF")
                canvas.drawCircle(cx, cy, min(width, height) * 0.34f, p)
                for (i in 0 until count) {
                    val angle = (-PI / 2.0) + (i.toDouble() / count) * 2.0 * PI
                    val nx = cx + (cos(angle) * width * 0.28f).toFloat()
                    val ny = cy + (sin(angle) * height * 0.31f).toFloat()
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = 4f
                    p.color = if (progress > 0.6f) Color.parseColor("#CCF5C469") else Color.parseColor("#AA7BE3FF")
                    canvas.drawLine(cx, cy, nx, ny, p)
                    p.style = Paint.Style.FILL
                    p.color = nodePalette[i % nodePalette.size]
                    canvas.drawCircle(nx, ny, 12f, p)
                }
                // Keystone Center Diamond
                val kd = Path().apply {
                    moveTo(cx, cy - 22f); lineTo(cx + 22f, cy); lineTo(cx, cy + 22f); lineTo(cx - 22f, cy); close()
                }
                p.style = Paint.Style.FILL
                p.color = Color.parseColor("#F5C469")
                canvas.drawPath(kd, p)
            }
            IdeaTreeVisualStyle.ORGANIC_TREE -> {
                val groundY = height * 0.86f
                // Soil glow
                p.shader = RadialGradient(
                    cx, groundY, width * 0.38f,
                    Color.parseColor("#5534D399"), Color.TRANSPARENT, Shader.TileMode.CLAMP,
                )
                canvas.drawOval(RectF(cx - width * 0.36f, groundY - 18f, cx + width * 0.36f, groundY + 26f), p)
                p.shader = null

                // Curved organic trunk
                val topY = groundY - height * (0.40f + progress * 0.30f)
                val trunkPath = Path().apply {
                    moveTo(cx, groundY)
                    cubicTo(cx - 8f, groundY - (groundY - topY) * 0.35f, cx + 10f, groundY - (groundY - topY) * 0.7f, cx, topY)
                }
                p.style = Paint.Style.STROKE
                p.strokeCap = Paint.Cap.ROUND
                p.strokeWidth = 11f
                p.color = Color.parseColor("#C29867")
                canvas.drawPath(trunkPath, p)

                // Canopy aura
                p.style = Paint.Style.FILL
                p.shader = RadialGradient(cx, topY + 12f, width * 0.28f, Color.parseColor("#407BE3FF"), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                canvas.drawCircle(cx, topY + 12f, width * 0.28f, p)
                p.shader = null

                val branches = (nodeCount - 1).coerceIn(2, 8)
                for (i in 0 until branches) {
                    val side = if (i % 2 == 0) -1f else 1f
                    val t = 0.38f + (i.toFloat() / branches.toFloat()) * 0.56f
                    val sy = groundY - (groundY - topY) * t
                    val ex = cx + side * (width * (0.17f + (i % 3) * 0.07f))
                    val ey = sy - height * (0.12f + (i / 2) * 0.04f)
                    val col = nodePalette[i % nodePalette.size]
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = 5f
                    p.color = col
                    val bp = Path().apply {
                        moveTo(cx, sy)
                        quadTo(cx + side * 26f, sy - 8f, ex, ey)
                    }
                    canvas.drawPath(bp, p)
                    p.style = Paint.Style.FILL
                    p.color = (col and 0x00FFFFFF) or 0x44000000
                    canvas.drawCircle(ex, ey, 16f, p)
                    p.color = col
                    canvas.drawCircle(ex, ey, 8.5f, p)
                }
                // Crown node
                p.style = Paint.Style.FILL
                p.color = Color.parseColor("#F5C469")
                canvas.drawCircle(cx, topY, 11f, p)
            }
            IdeaTreeVisualStyle.PIE_SUNBURST -> {
                val r = min(width, height) * 0.38f
                val slices = (nodeCount - 1).coerceIn(3, 8)
                val sweep = 360f / slices
                p.style = Paint.Style.STROKE
                p.strokeWidth = r * 0.44f
                val oval = RectF(cx - r * 0.72f, cy - r * 0.72f, cx + r * 0.72f, cy + r * 0.72f)
                for (i in 0 until slices) {
                    val col = nodePalette[i % nodePalette.size]
                    p.color = (col and 0x00FFFFFF) or 0xAA000000.toInt()
                    canvas.drawArc(oval, -90f + i * sweep + 2f, sweep - 4f, false, p)
                }
                p.style = Paint.Style.FILL
                p.color = Color.parseColor("#F5C469")
                canvas.drawCircle(cx, cy, r * 0.28f, p)
            }
            IdeaTreeVisualStyle.INVERTED_PYRAMID -> {
                val topY = height * 0.14f
                val botY = height * 0.86f
                val halfW = width * 0.36f
                val tri = Path().apply {
                    moveTo(cx - halfW, topY)
                    lineTo(cx + halfW, topY)
                    lineTo(cx, botY)
                    close()
                }
                p.style = Paint.Style.FILL
                p.shader = LinearGradient(cx, topY, cx, botY, Color.parseColor("#447BE3FF"), Color.parseColor("#55F5C469"), Shader.TileMode.CLAMP)
                canvas.drawPath(tri, p)
                p.shader = null
                p.style = Paint.Style.STROKE
                p.strokeWidth = 3f
                p.color = Color.parseColor("#997BE3FF")
                canvas.drawPath(tri, p)
                // Tier dots
                p.style = Paint.Style.FILL
                for (i in 0 until min(nodeCount, 7)) {
                    val tier = if (i == 0) 0 else if (i <= 2) 1 else 2
                    val f = (tier + 0.55f) / 3f
                    val y = botY - (botY - topY) * f
                    val span = halfW * f * 0.65f
                    val x = when {
                        tier == 0 -> cx
                        i % 2 == 0 -> cx + span * 0.65f
                        else -> cx - span * 0.65f
                    }
                    p.color = nodePalette[i % nodePalette.size]
                    canvas.drawCircle(x, y, if (tier == 0) 11f else 8f, p)
                }
            }
            IdeaTreeVisualStyle.SPHERE_3D -> Unit
        }
        return bmp
    }

    fun renderPlanetBitmap(
        width: Int,
        height: Int,
        nodeCount: Int,
        linkCount: Int,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) * 0.39f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // Atmospheric glow
        p.shader = RadialGradient(
            cx - r * 0.25f, cy - r * 0.25f, r * 1.35f,
            intArrayOf(Color.parseColor("#557BE3FF"), Color.parseColor("#331E3A6E"), Color.TRANSPARENT),
            floatArrayOf(0f, 0.6f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r * 1.25f, p)
        p.shader = null

        // Outer glass shell & wireframe meridians
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2.6f
        p.color = Color.parseColor("#997BE3FF")
        canvas.drawCircle(cx, cy, r, p)
        p.strokeWidth = 1.4f
        p.color = Color.parseColor("#407BE3FF")
        canvas.drawOval(RectF(cx - r, cy - r * 0.38f, cx + r, cy + r * 0.38f), p)
        canvas.drawOval(RectF(cx - r * 0.42f, cy - r, cx + r * 0.42f, cy + r), p)
        canvas.drawOval(RectF(cx - r * 0.80f, cy - r, cx + r * 0.80f, cy + r), p)

        // Fibonacci sphere points
        val n = nodeCount.coerceIn(3, 18)
        val golden = (PI * (3.0 - sqrt(5.0))).toFloat()
        val pts = ArrayList<Pair<Float, Float>>(n)
        for (i in 0 until n) {
            val y = 1f - ((i + 0.5f) / n.toFloat()) * 2f
            val rLat = sqrt((1f - y * y).coerceAtLeast(0f))
            val th = i * golden + 0.45f
            val x = cos(th) * rLat
            val z = sin(th) * rLat
            if (z >= -0.25f) {
                pts.add((cx + x * r * 0.86f) to (cy + y * r * 0.86f))
            }
        }

        // Luminous orbital links
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.color = Color.parseColor("#77F5C469")
        val maxEdges = min(linkCount.coerceAtLeast(2), (pts.size - 1).coerceAtLeast(0))
        for (i in 0 until maxEdges) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            val arc = Path().apply {
                moveTo(a.first, a.second)
                quadTo((a.first + b.first) * 0.5f, (a.second + b.second) * 0.5f - 18f, b.first, b.second)
            }
            canvas.drawPath(arc, p)
        }

        // Glowing nodes
        p.style = Paint.Style.FILL
        pts.forEachIndexed { idx, (px, py) ->
            val col = nodePalette[idx % nodePalette.size]
            p.color = (col and 0x00FFFFFF) or 0x44000000
            canvas.drawCircle(px, py, 12f, p)
            p.color = col
            canvas.drawCircle(px, py, 5.5f, p)
        }
        return bmp
    }
}
