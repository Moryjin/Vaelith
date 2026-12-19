package com.moryjin.moriyumi.ui.screens

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.graphics.Paint
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.data.GeoPoint
import com.moryjin.moriyumi.core.data.SolarWorldKeplerEngine
import com.moryjin.moriyumi.core.model.CustomPlanetRecord
import com.moryjin.moriyumi.core.model.DefaultSolarSystem
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.SolarMoonDef
import com.moryjin.moriyumi.core.model.SolarPlanetDef
import com.moryjin.moriyumi.core.model.WorldContinentPolygons
import com.moryjin.moriyumi.core.model.WorldCountryDirectory
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.moriyumi.core.ui.theme.LocalReduceMotion
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.core.ui.theme.VaelithPrimitives
import com.moryjin.moriyumi.core.ui.theme.parseHexColor
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
internal fun GlassCircleHudBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = VaelithPrimitives.Midnight800.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, VaelithPrimitives.Violet400.copy(alpha = 0.35f)),
    ) {
        IconButton(onClick = onClick, modifier = Modifier.size(38.dp)) {
            Icon(icon, contentDescription = desc, tint = VaelithPrimitives.Platinum200, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
internal fun CreateCustomPlanetDialog(
    onCreate: (CustomPlanetRecord) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    var name by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("") }
    var moonName by remember { mutableStateOf("") }
    var colorHex by remember { mutableStateOf("#A882FF") }
    var radiusScale by remember { mutableFloatStateOf(1.1f) }
    var hasRings by remember { mutableStateOf(true) }
    val palette = listOf("#7BE3FF", "#A882FF", "#F5C469", "#34D399", "#FB7185", "#FB923C")

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = c.surface, border = BorderStroke(1.dp, c.primary.copy(alpha = 0.5f))) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("🪐 إنشاء كوكب جديد في منظومتك"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(tr("اسم الكوكب (مثلاً: روايتي)")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = subtitle, onValueChange = { subtitle = it }, label = { Text(tr("وصف مختصر")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = moonName, onValueChange = { moonName = it }, label = { Text(tr("اسم قمر تابع (اختياري)")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    palette.forEach { hex ->
                        val col = parseHexColor(hex, c.primary)
                        Box(
                            modifier = Modifier.size(30.dp).clip(CircleShape).background(col).clickable { colorHex = hex },
                            contentAlignment = Alignment.Center,
                        ) { if (colorHex == hex) Text("✓", color = Color.Black, fontWeight = FontWeight.Bold) }
                    }
                }
                Text(trf("حجم الكوكب: %1\$sx", "%.1f".format(radiusScale)), style = MaterialTheme.typography.labelSmall, color = c.muted)
                Slider(value = radiusScale, onValueChange = { radiusScale = it }, valueRange = 0.6f..2.0f)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("حلقات فلكية حول الكوكب"), color = c.foreground)
                    Switch(checked = hasRings, onCheckedChange = { hasRings = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(tr("إلغاء"), color = c.muted) }
                    Button(
                        onClick = {
                            val moons = if (moonName.isNotBlank()) listOf(SolarMoonDef("m_${UUID.randomUUID().toString().take(6)}", moonName.trim(), tr("قمر مخصّص"))) else emptyList()
                            onCreate(
                                CustomPlanetRecord(
                                    id = "planet_${UUID.randomUUID().toString().take(8)}",
                                    nameAr = name.trim().ifBlank { tr("كوكب جديد") },
                                    subtitleAr = subtitle.trim().ifBlank { tr("عالم خاص بملاحظاتك") },
                                    primaryColorHex = colorHex,
                                    accentColorHex = colorHex,
                                    atmosphereHex = colorHex,
                                    radiusScale = radiusScale,
                                    orbitDistance = 1.38f,
                                    hasRings = hasRings,
                                    moons = moons,
                                ),
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                    ) { Text(tr("إنشاء الكوكب"), fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

// ==================== 3D PROJECTION & CINEMATIC PLANET / EARTH RENDERERS ====================

internal data class Projected3D(val x: Float, val y: Float, val z: Float)

internal fun projectGeo3D(
    latDeg: Float,
    lonDeg: Float,
    camLatDeg: Float,
    camLonDeg: Float,
    cx: Float,
    cy: Float,
    radius: Float,
): Projected3D {
    val lat = latDeg * (PI / 180.0)
    val lon = (lonDeg - camLonDeg) * (PI / 180.0)
    val pitch = camLatDeg * (PI / 180.0)

    val x0 = cos(lat) * sin(lon)
    val y0 = sin(lat)
    val z0 = cos(lat) * cos(lon)

    val y1 = y0 * cos(pitch) - z0 * sin(pitch)
    val z1 = y0 * sin(pitch) + z0 * cos(pitch)

    return Projected3D(
        x = (cx + x0 * radius).toFloat(),
        y = (cy - y1 * radius).toFloat(),
        z = z1.toFloat(),
    )
}

internal fun DrawScope.drawStarfieldWithWarp(
    stars: List<Triple<Float, Float, Float>>,
    warpIntensity: Float,
    elapsedSec: Float,
) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.42f
    stars.forEachIndexed { i, (sx, sy, depth) ->
        val x = sx * size.width
        val y = sy * size.height
        val twinkle = 0.45f + 0.55f * ((sin(elapsedSec * 1.6f + i) + 1f) * 0.5f)
        val alpha = (0.28f + depth * 0.55f) * twinkle
        if (warpIntensity > 0.05f) {
            val dx = x - cx
            val dy = y - cy
            val streakLen = warpIntensity * depth * 54f
            val dist = hypot(dx, dy).coerceAtLeast(1f)
            drawLine(
                color = Color(0xFFBEEBFF).copy(alpha = alpha),
                start = Offset(x, y),
                end = Offset(x + (dx / dist) * streakLen, y + (dy / dist) * streakLen),
                strokeWidth = 1.4f + depth * 1.6f,
            )
        } else {
            drawCircle(
                color = Color(0xFFE0F2FE).copy(alpha = alpha),
                radius = 1.1f + depth * 1.6f,
                center = Offset(x, y),
            )
        }
    }
}

internal fun DrawScope.drawCinematicPlanetBody(
    planet: SolarPlanetDef,
    center: Offset,
    radius: Float,
    elapsedSec: Float,
    showMoonsInMini: Boolean,
) {
    val primary = parseHexColor(planet.primaryColorHex, Color(0xFF38BDF8))
    val accent = parseHexColor(planet.accentColorHex, Color(0xFF1D4ED8))
    val atmo = parseHexColor(planet.atmosphereHex, Color(0xFF7BE3FF))

    // Back Ring Half (Saturn / Uranus / Custom Rings)
    if (planet.hasRings) {
        drawPlanetRingHalf(center, radius, parseHexColor(planet.ringColorHex, Color(0xFFEAD6A8)), frontHalf = false)
    }

    // Atmospheric Corona / Fresnel Halo
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(atmo.copy(alpha = if (planet.isSun) 0.58f else 0.34f), Color.Transparent),
            center = center,
            radius = radius * if (planet.isSun) 2.25f else 1.55f,
        ),
        radius = radius * if (planet.isSun) 2.25f else 1.55f,
        center = center,
    )

    // Illuminated 3D Sphere Gradient (Directional Sunlight Top-Right -> Crescent Night Terminator Bottom-Left)
    val litOffset = Offset(center.x + radius * 0.34f, center.y - radius * 0.34f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = if (planet.isSun) listOf(Color(0xFFFFFBEB), primary, accent)
            else listOf(atmo.copy(alpha = 0.9f), primary, accent, Color(0xFF040A16)),
            center = litOffset,
            radius = radius * 1.68f,
        ),
        radius = radius,
        center = center,
    )

    // Iconic Jupiter Atmospheric Storm Bands + Great Red Spot
    if (planet.id == "jupiter" && radius > 22f) {
        for (band in -2..2) {
            val by = center.y + band * radius * 0.28f
            val halfW = sqrt((radius * radius - (by - center.y) * (by - center.y)).coerceAtLeast(0f)) * 0.94f
            drawLine(
                color = (if (band % 2 == 0) Color(0xFFFDE68A) else Color(0xFF9A3412)).copy(alpha = 0.32f),
                start = Offset(center.x - halfW, by),
                end = Offset(center.x + halfW, by),
                strokeWidth = radius * 0.14f,
            )
        }
        drawOval(
            color = Color(0xFFDC2626).copy(alpha = 0.52f),
            topLeft = Offset(center.x + radius * 0.12f, center.y + radius * 0.14f),
            size = Size(radius * 0.36f, radius * 0.22f),
        )
    }

    // Specular Atmospheric Rim
    drawCircle(
        color = atmo.copy(alpha = 0.45f),
        radius = radius,
        center = center,
        style = Stroke(width = 1.8f),
    )

    // Front Ring Half crossing IN FRONT of planet!
    if (planet.hasRings) {
        drawPlanetRingHalf(center, radius, parseHexColor(planet.ringColorHex, Color(0xFFEAD6A8)), frontHalf = true)
    }

    // Subtle mini moons in Orrery view
    if (showMoonsInMini && planet.moons.isNotEmpty() && radius >= 14f) {
        planet.moons.take(2).forEach { m ->
            val mp = SolarWorldKeplerEngine.moonPosition3D(m, elapsedSec, radius)
            drawCircle(
                color = parseHexColor(m.primaryColorHex, Color.White),
                radius = (radius * 0.17f).coerceIn(2.5f, 5.5f),
                center = Offset(center.x + mp.dx * 0.9f, center.y + mp.dy * 0.9f),
            )
        }
    }
}

internal fun DrawScope.drawPlanetRingHalf(center: Offset, radius: Float, ringColor: Color, frontHalf: Boolean) {
    val rx = radius * 1.92f
    val ry = radius * 0.54f
    val startAngle = if (frontHalf) 0f else 180f
    drawArc(
        color = ringColor.copy(alpha = if (frontHalf) 0.68f else 0.36f),
        startAngle = startAngle,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(center.x - rx, center.y - ry),
        size = Size(rx * 2f, ry * 2f),
        style = Stroke(width = (radius * 0.22f).coerceIn(3f, 22f)),
    )
    drawArc(
        color = Color.White.copy(alpha = if (frontHalf) 0.32f else 0.16f),
        startAngle = startAngle,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(center.x - rx * 0.86f, center.y - ry * 0.86f),
        size = Size(rx * 1.72f, ry * 1.72f),
        style = Stroke(width = (radius * 0.08f).coerceIn(1.5f, 8f)),
    )
}

internal fun DrawScope.drawOrbitingMoon(center: Offset, radius: Float, moon: SolarMoonDef) {
    val col = parseHexColor(moon.primaryColorHex, Color(0xFFE2E8F0))
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White, col, Color(0xFF1E293B)),
            center = Offset(center.x + radius * 0.3f, center.y - radius * 0.3f),
            radius = radius * 1.5f,
        ),
        radius = radius,
        center = center,
    )
}

internal fun DrawScope.drawMoonHero(center: Offset, radius: Float, color: Color, nameAr: String) {
    drawCircle(
        brush = Brush.radialGradient(listOf(color.copy(alpha = 0.35f), Color.Transparent), center, radius * 1.5f),
        radius = radius * 1.5f,
        center = center,
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White, color, Color(0xFF0F172A)),
            center = Offset(center.x + radius * 0.32f, center.y - radius * 0.32f),
            radius = radius * 1.6f,
        ),
        radius = radius,
        center = center,
    )
    drawArabicLabel("🌙 $nameAr", center.x, center.y + radius + 36f, Color(0xFFFDE68A), 34f)
}

private val reusableSolarPath = Path()
private val reusableSolarLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    textAlign = Paint.Align.CENTER
    isFakeBoldText = true
    setShadowLayer(6f, 0f, 2f, android.graphics.Color.argb(200, 2, 8, 20))
}

internal fun DrawScope.drawCinematicEarthWithContinents(
    center: Offset,
    radius: Float,
    camLatDeg: Float,
    camLonDeg: Float,
    earthNotePins: List<Pair<NoteItem, GeoPoint>>,
    focusedNoteId: String?,
    earthNoteArcs: List<Pair<GeoPoint, GeoPoint>>,
    flightFrom: Pair<Float, Float>?,
    flightTo: Pair<Float, Float>?,
    flightProgress: Float,
    phaseSec: Float,
) {
    // 1. Atmospheric Fresnel Glow
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF38BDF8).copy(alpha = 0.36f), Color.Transparent),
            center = center,
            radius = radius * 1.38f,
        ),
        radius = radius * 1.38f,
        center = center,
    )

    // 2. Deep Sapphire Ocean Sphere
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF1E6FA8), Color(0xFF0C3B68), Color(0xFF051830)),
            center = Offset(center.x + radius * 0.28f, center.y - radius * 0.28f),
            radius = radius * 1.55f,
        ),
        radius = radius,
        center = center,
    )

    // 3. Subtle Graticule Lat/Lon Lines (front hemisphere only, zero-allocation reusable Path)
    for (latDeg in listOf(-60f, -30f, 0f, 30f, 60f)) {
        reusableSolarPath.rewind()
        var started = false
        for (lonStep in -180..180 step 10) {
            val p = projectGeo3D(latDeg, lonStep.toFloat(), camLatDeg, camLonDeg, center.x, center.y, radius)
            if (p.z > 0.02f) {
                if (!started) { reusableSolarPath.moveTo(p.x, p.y); started = true } else reusableSolarPath.lineTo(p.x, p.y)
            } else {
                started = false
            }
        }
        drawPath(reusableSolarPath, color = VaelithPrimitives.Platinum200.copy(alpha = if (latDeg == 0f) 0.20f else 0.09f), style = Stroke(width = 1.2f))
    }

    // 4. Offline Vector Continents & Coastlines — True 3D Spherical Horizon Clipping (zero rotation distortion!)
    WorldContinentPolygons.POLYGONS.forEach { poly ->
        val clipped = com.moryjin.moriyumi.core.data.EarthGlobeClipper.projectAndClipPolygon(
            latLonPolygon = poly,
            camLatDeg = camLatDeg,
            camLonDeg = camLonDeg,
            cx = center.x,
            cy = center.y,
            radius = radius,
        )
        if (clipped.size >= 3) {
            reusableSolarPath.rewind()
            reusableSolarPath.moveTo(clipped[0].x, clipped[0].y)
            for (i in 1 until clipped.size) {
                reusableSolarPath.lineTo(clipped[i].x, clipped[i].y)
            }
            reusableSolarPath.close()
            drawPath(reusableSolarPath, color = Color(0xFF22A07B).copy(alpha = 0.46f))
            drawPath(reusableSolarPath, color = Color(0xFF66E6B0).copy(alpha = 0.80f), style = Stroke(width = 2.0f))
        }
    }

    // 5. Coordinate-based [[WikiLink]] Orbital Arcs between Earth notes
    earthNoteArcs.forEach { (src, dst) ->
        reusableSolarPath.rewind()
        var started = false
        for (step in 0..18) {
            val t = step / 18f
            val pt = SolarWorldKeplerEngine.greatCircleInterpolate(src.latDeg, src.lonDeg, dst.latDeg, dst.lonDeg, t)
            val lift = 1f + sin(t * PI.toFloat()) * 0.22f
            val p = projectGeo3D(pt.latDeg, pt.lonDeg, camLatDeg, camLonDeg, center.x, center.y, radius * lift)
            if (p.z > 0f) {
                if (!started) { reusableSolarPath.moveTo(p.x, p.y); started = true } else reusableSolarPath.lineTo(p.x, p.y)
            } else started = false
        }
        drawPath(reusableSolarPath, color = VaelithPrimitives.Violet300.copy(alpha = 0.80f), style = Stroke(width = 2.6f))
    }

    // 6. Active Great-Circle Flight Trail Arc during Continent Flyover
    if (flightFrom != null && flightTo != null && flightProgress < 0.99f) {
        reusableSolarPath.rewind()
        var started = false
        val steps = 20
        for (i in 0..steps) {
            val t = (i / steps.toFloat()) * flightProgress
            val pt = SolarWorldKeplerEngine.greatCircleInterpolate(flightFrom.first, flightFrom.second, flightTo.first, flightTo.second, t)
            val lift = 1f + sin(t * PI.toFloat()) * 0.16f
            val p = projectGeo3D(pt.latDeg, pt.lonDeg, camLatDeg, camLonDeg, center.x, center.y, radius * lift)
            if (p.z > 0f) {
                if (!started) { reusableSolarPath.moveTo(p.x, p.y); started = true } else reusableSolarPath.lineTo(p.x, p.y)
            }
        }
        drawPath(reusableSolarPath, color = VaelithPrimitives.Violet400.copy(alpha = 0.9f), style = Stroke(width = 3.2f))
    }

    // 7. Coordinate Note Pins on Earth (no country labels)
    val placedLabels = mutableListOf<Offset>()
    earthNotePins.forEach { (note, coord) ->
        val p = projectGeo3D(coord.latDeg, coord.lonDeg, camLatDeg, camLonDeg, center.x, center.y, radius)
        if (p.z <= 0.14f) return@forEach

        val isFocused = note.id == focusedNoteId
        val pinRadius = if (isFocused) 8.5f else 6.5f
        val pinColor = if (isFocused) VaelithPrimitives.Violet300 else Color(0xFFF5C469)

        if (isFocused) {
            val pulse = 1.7f + 0.8f * ((sin(phaseSec * 3.5f) + 1f) * 0.5f)
            drawCircle(VaelithPrimitives.Violet400.copy(alpha = 0.48f), radius = pinRadius * pulse, center = Offset(p.x, p.y), style = Stroke(width = 2.2f))
        }
        drawCircle(pinColor, radius = pinRadius, center = Offset(p.x, p.y))

        val labelPt = Offset(p.x, p.y - pinRadius - 10f)
        val collides = placedLabels.any { existing ->
            kotlin.math.abs(existing.x - labelPt.x) < 110f && kotlin.math.abs(existing.y - labelPt.y) < 30f
        }
        if (isFocused || !collides) {
            placedLabels += labelPt
            val noteLabel = if (note.isSecretLocked) tr("ملاحظة سرّية") else deriveDisplayTitle(note.title, note.content).take(20)
            drawArabicLabel(
                text = noteLabel,
                x = labelPt.x,
                y = labelPt.y,
                color = if (isFocused) VaelithPrimitives.Violet300 else VaelithPrimitives.Ivory100,
                textSizePx = if (isFocused) 27f else 22f,
            )
        }
    }

    // 8. Specular Atmospheric Rim
    drawCircle(VaelithPrimitives.Violet400.copy(alpha = 0.45f), radius = radius, center = center, style = Stroke(width = 2.2f))
}

internal fun DrawScope.drawArabicLabel(text: String, x: Float, y: Float, color: Color, textSizePx: Float) {
    reusableSolarLabelPaint.color = color.toArgb()
    reusableSolarLabelPaint.textSize = textSizePx
    drawContext.canvas.nativeCanvas.drawText(text, x, y, reusableSolarLabelPaint)
}
