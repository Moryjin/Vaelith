package com.moryjin.vaelith.desktop.ui.studios

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.moryjin.moriyumi.core.data.SolarWorldKeplerEngine
import com.moryjin.moriyumi.core.model.CustomPlanetRecord
import com.moryjin.moriyumi.core.model.DefaultSolarSystem
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.SolarMoonDef
import com.moryjin.moriyumi.core.model.SolarPlanetDef
import com.moryjin.moriyumi.core.model.WorldContinentPolygons
import com.moryjin.moriyumi.core.model.WorldCountryDirectory
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.vaelith.desktop.state.DesktopVaultController
import com.moryjin.vaelith.desktop.ui.theme.LocalReduceMotion
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object SolarAndEarthLogic {
    fun mergePlanets(
        defaults: List<SolarPlanetDef>,
        customs: List<CustomPlanetRecord>,
    ): List<SolarPlanetDef> {
        val overrides = customs.filter { it.isOverrideForDefault }.associateBy { it.id }
        val base = defaults.map { def ->
            val ov = overrides[def.id]
            if (ov != null) {
                def.copy(
                    nameAr = ov.nameAr,
                    subtitleAr = ov.subtitleAr,
                    primaryColorHex = ov.primaryColorHex,
                    accentColorHex = ov.accentColorHex,
                    atmosphereHex = ov.atmosphereHex,
                    radiusScale = ov.radiusScale,
                    orbitDistance = ov.orbitDistance,
                    eccentricity = ov.eccentricity,
                    hasRings = ov.hasRings,
                    moons = ov.moons.ifEmpty { def.moons },
                )
            } else {
                def
            }
        }
        val added = customs.filterNot { it.isOverrideForDefault }.map { rec ->
            SolarPlanetDef(
                id = rec.id,
                nameAr = rec.nameAr,
                subtitleAr = rec.subtitleAr,
                primaryColorHex = rec.primaryColorHex,
                accentColorHex = rec.accentColorHex,
                atmosphereHex = rec.atmosphereHex,
                baseRadiusFactor = 0.82f,
                orbitDistance = rec.orbitDistance,
                eccentricity = rec.eccentricity,
                hasRings = rec.hasRings,
                radiusScale = rec.radiusScale,
                isCustom = true,
                moons = rec.moons,
            )
        }
        return base + added
    }

    fun filterNotesByPlanet(notes: List<NoteItem>, planetId: String): List<NoteItem> {
        val nowMs = System.currentTimeMillis()
        return notes.filter {
            !it.isTrashed && !it.isSecretLocked &&
                (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs &&
                it.planetId == planetId
        }
    }

    fun filterNotesByCountry(notes: List<NoteItem>, countryCode: String): List<NoteItem> {
        val nowMs = System.currentTimeMillis()
        return notes.filter {
            !it.isTrashed && !it.isSecretLocked &&
                (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs &&
                it.countryCode.equals(countryCode, ignoreCase = true)
        }
    }
}

data class ProjectedGeoPoint(
    val x: Float,
    val y: Float,
    val z: Float,
    val visible: Boolean,
)

/**
 * Orthographic 3D spherical projection for the offline Vector Earth Globe
 * (ported from Android SolarSystemCanvasRenderer).
 */
object EarthGlobeProjection {
    private const val DEG_TO_RAD = PI / 180.0

    fun projectGeo3D(
        latDeg: Float,
        lonDeg: Float,
        centerLatDeg: Float,
        centerLonDeg: Float,
        radius: Float,
        cx: Float,
        cy: Float,
    ): ProjectedGeoPoint {
        val phi = latDeg * DEG_TO_RAD
        val lambda = lonDeg * DEG_TO_RAD
        val phi0 = centerLatDeg * DEG_TO_RAD
        val lambda0 = centerLonDeg * DEG_TO_RAD
        val dLambda = lambda - lambda0

        val cosPhi = cos(phi)
        val sinPhi = sin(phi)
        val cosPhi0 = cos(phi0)
        val sinPhi0 = sin(phi0)
        val cosDL = cos(dLambda)
        val sinDL = sin(dLambda)

        val z = sinPhi0 * sinPhi + cosPhi0 * cosPhi * cosDL
        val x = cosPhi * sinDL
        val y = -(cosPhi0 * sinPhi - sinPhi0 * cosPhi * cosDL)
        return ProjectedGeoPoint(
            x = cx + (x * radius).toFloat(),
            y = cy + (y * radius).toFloat(),
            z = z.toFloat(),
            visible = z >= -0.04,
        )
    }
}

private fun hexToColor(hex: String, fallback: Color): Color = runCatching {
    Color(("FF" + hex.removePrefix("#")).toLong(16))
}.getOrDefault(fallback)

@Composable
fun SolarSystemAndEarthStudio(
    controller: DesktopVaultController,
) {
    val c = VaelithDesktopTheme.colors
    val reduceMotion = LocalReduceMotion.current
    val customPlanets by controller.repo.customPlanets.collectAsState()
    val summaries by controller.repo.activeSummaries.collectAsState()
    val uiScope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()

    var allNotes by remember { mutableStateOf<List<NoteItem>>(emptyList()) }
    LaunchedEffect(summaries) {
        allNotes = controller.repo.getAllActiveNotesOnce(unlockSecrets = false)
    }

    val planets = remember(customPlanets) { SolarAndEarthLogic.mergePlanets(DefaultSolarSystem.PLANETS, customPlanets) }
    var earthMapMode by remember { mutableStateOf(false) }
    var selectedPlanetId by remember { mutableStateOf(DefaultSolarSystem.EARTH_ID) }
    var selectedContinentId by remember { mutableStateOf(WorldCountryDirectory.CONTINENTS.first().id) }
    var selectedCountryCode by remember { mutableStateOf<String?>(null) }
    var countrySearchQuery by remember { mutableStateOf("") }
    var globeCenterLat by remember { mutableStateOf(24.0f) }
    var globeCenterLon by remember { mutableStateOf(36.0f) }
    var showCustomPlanetDialog by remember { mutableStateOf(false) }
    var orbitTilt by remember { mutableStateOf(0.46f) }
    var orbitYaw by remember { mutableStateOf(0f) }
    var simTimeSec by remember { mutableStateOf(0f) }

    var solarSpeed by remember { mutableStateOf(0.30f) }
    LaunchedEffect(reduceMotion, earthMapMode, solarSpeed) {
        if (reduceMotion || earthMapMode) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val dt = ((ns - lastNs) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
                    simTimeSec += dt * solarSpeed
                }
                lastNs = ns
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        VaelithGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(if (earthMapMode) Icons.Rounded.TravelExplore else Icons.Rounded.Public, contentDescription = null, tint = c.primary)
                    Column {
                        Text(if (earthMapMode) "خريطة دول كوكب الأرض (${WorldCountryDirectory.COUNTRIES.size} دولة)" else "النظام الشمسي 3D والكواكب المخصّصة", style = MaterialTheme.typography.titleLarge, color = c.foreground)
                        Text("اسحب بالماوس لتدوير المنظور واستكشاف ملاحظاتك الموزّعة على الكواكب والدول", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (!earthMapMode) c.primary.copy(alpha = 0.22f) else c.surface,
                        border = BorderStroke(1.dp, if (!earthMapMode) c.primary else c.border),
                        modifier = Modifier.clickable { earthMapMode = false },
                    ) {
                        Text("النظام الشمسي 3D", style = MaterialTheme.typography.labelLarge, color = c.foreground, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (earthMapMode) c.primary.copy(alpha = 0.22f) else c.surface,
                        border = BorderStroke(1.dp, if (earthMapMode) c.primary else c.border),
                        modifier = Modifier.clickable { earthMapMode = true },
                    ) {
                        Text("خريطة دول الأرض", style = MaterialTheme.typography.labelLarge, color = c.foreground, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
            }
            if (!earthMapMode) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("سرعة الدورة الفلكية:", style = MaterialTheme.typography.labelMedium, color = c.muted)
                    com.moryjin.moriyumi.core.model.SolarSpeedPreset.entries.forEach { preset ->
                        val active = kotlin.math.abs(solarSpeed - preset.multiplier) < 0.02f
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) c.primary.copy(alpha = 0.22f) else c.surface,
                            border = BorderStroke(1.dp, if (active) c.primary else c.border),
                            modifier = Modifier.clickable { solarSpeed = preset.multiplier },
                        ) {
                            Text(preset.label, style = MaterialTheme.typography.labelSmall, color = if (active) c.foreground else c.muted, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            // Left: Interactive 3D Solar or Earth Map Canvas
            VaelithGlassCard(modifier = Modifier.weight(1.7f).fillMaxHeight(), contentPadding = PaddingValues(12.dp)) {
                if (!earthMapMode) {
                    Canvas(
                        modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                orbitYaw += drag.x * 0.008f
                                orbitTilt = (orbitTilt + drag.y * 0.004f).coerceIn(0.22f, 0.92f)
                            }
                        },
                    ) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val maxRadius = (minOf(size.width, size.height) * 0.44f).coerceAtLeast(80f)

                        // Deep-space starfield
                        for (s in 0 until 70) {
                            val sx = ((s * 197.3f) % 1f) * size.width
                            val sy = ((s * 311.7f) % 1f) * size.height
                            drawCircle(Color.White.copy(alpha = 0.18f + (s % 5) * 0.08f), radius = if (s % 7 == 0) 1.8f else 1.1f, center = Offset(sx, sy))
                        }

                        // Orbital ellipses + Keplerian 3D planets
                        planets.forEach { planet ->
                            val rOrbit = planet.orbitDistance * maxRadius
                            if (!planet.isSun && rOrbit > 6f) {
                                drawOval(
                                    color = c.border.copy(alpha = 0.45f),
                                    topLeft = Offset(cx - rOrbit, cy - rOrbit * orbitTilt),
                                    size = Size(rOrbit * 2f, rOrbit * 2f * orbitTilt),
                                    style = Stroke(width = 1.1f),
                                )
                            }
                            val angle = planet.initialAngleRad + orbitYaw + simTimeSec * planet.keplerAngularSpeed
                            val px = cx + cos(angle) * rOrbit
                            val py = cy + sin(angle) * rOrbit * orbitTilt
                            val pr = (planet.effectiveRadius * 16f).coerceIn(7f, 34f)
                            val primaryColor = hexToColor(planet.primaryColorHex, c.primary)
                            val atmoColor = hexToColor(planet.atmosphereHex, c.primary)

                            drawCircle(
                                brush = Brush.radialGradient(listOf(atmoColor.copy(alpha = 0.42f), Color.Transparent), center = Offset(px, py), radius = pr * 2.1f),
                                radius = pr * 2.1f,
                                center = Offset(px, py),
                            )
                            if (planet.hasRings) {
                                drawOval(
                                    color = hexToColor(planet.ringColorHex, Color(0xFFE5CFA3)).copy(alpha = 0.7f),
                                    topLeft = Offset(px - pr * 1.9f, py - pr * 0.55f),
                                    size = Size(pr * 3.8f, pr * 1.1f),
                                    style = Stroke(width = 2.6f),
                                )
                            }
                            drawCircle(color = primaryColor, radius = pr, center = Offset(px, py))
                            if (planet.id == selectedPlanetId) {
                                drawCircle(color = Color.White, radius = pr + 4f, center = Offset(px, py), style = Stroke(width = 2f))
                            }
                            // Moons
                            planet.moons.forEach { moon ->
                                val ma = moon.phaseOffsetRad + simTimeSec * moon.speedFactor
                                val mr = pr * moon.orbitRadiusFactor
                                drawCircle(
                                    color = hexToColor(moon.primaryColorHex, Color.LightGray),
                                    radius = (pr * moon.radiusFactor).coerceIn(2.5f, 7f),
                                    center = Offset(px + cos(ma) * mr, py + sin(ma) * mr * orbitTilt),
                                )
                            }
                            val label = textMeasurer.measure(planet.nameAr, TextStyle(color = c.foreground, fontSize = 11.sp))
                            drawText(label, topLeft = Offset(px - label.size.width / 2f, py + pr + 5f))
                        }
                    }
                } else {
                    // True 3D Rotatable Earth Globe (WorldContinentPolygons + Great-Circle WikiLink Arcs)
                    val crossCountryArcs = remember(allNotes) { SolarWorldKeplerEngine.computeCrossCountryArcs(allNotes) }
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                            WorldCountryDirectory.CONTINENTS.forEach { cont ->
                                val active = cont.id == selectedContinentId
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) c.primary.copy(alpha = 0.22f) else c.surface,
                                    border = BorderStroke(1.dp, if (active) c.primary else c.border),
                                    modifier = Modifier.clickable {
                                        selectedContinentId = cont.id
                                        selectedCountryCode = null
                                        globeCenterLat = cont.centerLatDeg
                                        globeCenterLon = cont.centerLonDeg
                                    },
                                ) {
                                    Text(cont.nameAr, style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                }
                            }
                        }
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        globeCenterLon = ((globeCenterLon - drag.x * 0.28f + 540f) % 360f) - 180f
                                        globeCenterLat = (globeCenterLat + drag.y * 0.24f).coerceIn(-75f, 75f)
                                    }
                                },
                        ) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val radius = (minOf(size.width, size.height) * 0.43f).coerceAtLeast(90f)

                            // Atmospheric outer halo + Deep Ocean Sphere
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color(0xFF42A5F5).copy(alpha = 0.34f), Color.Transparent),
                                    center = Offset(cx, cy),
                                    radius = radius * 1.18f,
                                ),
                                radius = radius * 1.18f,
                                center = Offset(cx, cy),
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color(0xFF174A8B), Color(0xFF0A1D3B), Color(0xFF061024)),
                                    center = Offset(cx - radius * 0.24f, cy - radius * 0.24f),
                                    radius = radius * 1.25f,
                                ),
                                radius = radius,
                                center = Offset(cx, cy),
                            )

                            // 3D Latitude & Longitude Graticule
                            for (lat in listOf(-60f, -30f, 0f, 30f, 60f)) {
                                val gPath = Path()
                                var drawing = false
                                for (lon in -180..180 step 6) {
                                    val p = EarthGlobeProjection.projectGeo3D(lat, lon.toFloat(), globeCenterLat, globeCenterLon, radius, cx, cy)
                                    if (p.visible) {
                                        if (!drawing) { gPath.moveTo(p.x, p.y); drawing = true } else gPath.lineTo(p.x, p.y)
                                    } else {
                                        drawing = false
                                    }
                                }
                                drawPath(gPath, color = Color(0xFF6EC6FF).copy(alpha = if (lat == 0f) 0.26f else 0.13f), style = Stroke(width = 1f))
                            }
                            for (lon in -180 until 180 step 30) {
                                val mPath = Path()
                                var drawing = false
                                for (lat in -84..84 step 6) {
                                    val p = EarthGlobeProjection.projectGeo3D(lat.toFloat(), lon.toFloat(), globeCenterLat, globeCenterLon, radius, cx, cy)
                                    if (p.visible) {
                                        if (!drawing) { mPath.moveTo(p.x, p.y); drawing = true } else mPath.lineTo(p.x, p.y)
                                    } else {
                                        drawing = false
                                    }
                                }
                                drawPath(mPath, color = Color(0xFF6EC6FF).copy(alpha = 0.12f), style = Stroke(width = 1f))
                            }

                            // Vector Continents — True 3D Spherical Horizon Clipping (zero rotation distortion!)
                            WorldContinentPolygons.POLYGONS.forEach { poly ->
                                val clipped = com.moryjin.moriyumi.core.data.EarthGlobeClipper.projectAndClipPolygon(
                                    latLonPolygon = poly,
                                    camLatDeg = globeCenterLat,
                                    camLonDeg = globeCenterLon,
                                    cx = cx,
                                    cy = cy,
                                    radius = radius,
                                )
                                if (clipped.size >= 3) {
                                    val landPath = Path().apply {
                                        moveTo(clipped[0].x, clipped[0].y)
                                        for (i in 1 until clipped.size) {
                                            lineTo(clipped[i].x, clipped[i].y)
                                        }
                                        close()
                                    }
                                    drawPath(landPath, color = Color(0xFF1F6F5C).copy(alpha = 0.64f))
                                    drawPath(landPath, color = Color(0xFF67E8B5).copy(alpha = 0.78f), style = Stroke(width = 1.4f))
                                }
                            }

                            // Great-circle cross-country WikiLink arcs
                            crossCountryArcs.forEach { (src, dst) ->
                                val arcPath = Path()
                                var started = false
                                for (step in 0..24) {
                                    val t = step / 24f
                                    val gp = SolarWorldKeplerEngine.greatCircleInterpolate(src.latDeg, src.lonDeg, dst.latDeg, dst.lonDeg, t)
                                    val lift = 1f + sin(t * PI).toFloat() * 0.14f
                                    val p = EarthGlobeProjection.projectGeo3D(gp.latDeg, gp.lonDeg, globeCenterLat, globeCenterLon, radius * lift, cx, cy)
                                    if (p.visible) {
                                        if (!started) { arcPath.moveTo(p.x, p.y); started = true } else arcPath.lineTo(p.x, p.y)
                                    } else {
                                        started = false
                                    }
                                }
                                drawPath(arcPath, color = c.primary.copy(alpha = 0.85f), style = Stroke(width = 2.2f))
                            }

                            // Country Beacons on visible hemisphere
                            WorldCountryDirectory.COUNTRIES.forEach { country ->
                                val p = EarthGlobeProjection.projectGeo3D(country.latDeg, country.lonDeg, globeCenterLat, globeCenterLon, radius, cx, cy)
                                if (!p.visible) return@forEach
                                val inContinent = country.continentId == selectedContinentId
                                val noteCount = allNotes.count { it.countryCode.equals(country.code, ignoreCase = true) }
                                val isSel = country.code == selectedCountryCode
                                val r = when {
                                    isSel -> 8.5f
                                    noteCount > 0 -> 6.5f
                                    inContinent -> 4.5f
                                    else -> 2.8f
                                }
                                if (isSel || noteCount > 0) {
                                    drawCircle(
                                        color = (if (isSel) Color.White else c.success).copy(alpha = 0.28f),
                                        radius = r + 6f,
                                        center = Offset(p.x, p.y),
                                    )
                                }
                                drawCircle(
                                    color = when {
                                        isSel -> Color.White
                                        noteCount > 0 -> c.success
                                        inContinent -> c.primary
                                        else -> Color.White.copy(alpha = 0.45f)
                                    },
                                    radius = r,
                                    center = Offset(p.x, p.y),
                                )
                                if (p.z > 0.25f && (isSel || noteCount > 0 || (inContinent && country.priority == 1))) {
                                    val lbl = textMeasurer.measure(country.nameAr, TextStyle(color = Color.White, fontSize = 10.sp))
                                    drawText(lbl, topLeft = Offset((p.x - lbl.size.width / 2f).coerceIn(4f, size.width - lbl.size.width - 4f), (p.y + r + 2f).coerceAtMost(size.height - 16f)))
                                }
                            }

                            // Outer crisp globe border
                            drawCircle(color = Color(0xFF7DD3FC).copy(alpha = 0.55f), radius = radius, center = Offset(cx, cy), style = Stroke(width = 1.8f))
                        }
                    }
                }
            }

            // Right Inspector: Planets/Countries List + Custom Planet Creator + Filtered Notes
            VaelithGlassCard(modifier = Modifier.weight(0.95f).fillMaxHeight(), contentPadding = PaddingValues(16.dp)) {
                if (!earthMapMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("كواكب المنظومة (${planets.size})", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                        VaelithPrimaryButton(
                            text = "كوكب مخصّص",
                            icon = Icons.Rounded.Add,
                            onClick = { showCustomPlanetDialog = true },
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    val planetNotes = remember(allNotes, selectedPlanetId) { SolarAndEarthLogic.filterNotesByPlanet(allNotes, selectedPlanetId) }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                        items(planets, key = { it.id }) { p ->
                            val isSel = p.id == selectedPlanetId
                            val count = allNotes.count { it.planetId == p.id }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSel) c.primary.copy(alpha = 0.18f) else c.surfaceElevated,
                                border = BorderStroke(1.dp, if (isSel) c.primary else c.border),
                                modifier = Modifier.fillMaxWidth().clickable { selectedPlanetId = p.id },
                            ) {
                                Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column {
                                        Text(p.nameAr, style = MaterialTheme.typography.titleSmall, color = c.foreground)
                                        Text(p.subtitleAr, style = MaterialTheme.typography.labelSmall, color = c.muted)
                                    }
                                    Text("$count", style = MaterialTheme.typography.labelMedium, color = c.primary)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("ملاحظات الكوكب المحدد (${planetNotes.size})", style = MaterialTheme.typography.labelLarge, color = c.primary)
                    planetNotes.take(4).forEach { note ->
                        Text(
                            text = "• ${deriveDisplayTitle(note.title, note.content)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.foreground,
                            modifier = Modifier.padding(vertical = 3.dp).clickable { uiScope.launch { controller.openNote(note.id) } },
                        )
                    }
                } else {
                    val displayedCountries = remember(selectedContinentId, countrySearchQuery) {
                        if (countrySearchQuery.isNotBlank()) {
                            SolarWorldKeplerEngine.searchCountries(countrySearchQuery)
                        } else {
                            WorldCountryDirectory.COUNTRIES.filter { it.continentId == selectedContinentId }
                        }
                    }
                    Text("دول كوكب الأرض (${displayedCountries.size})", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = countrySearchQuery,
                        onValueChange = { countrySearchQuery = it },
                        placeholder = { Text("ابحث عن دولة بالاسم أو الرمز...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                        items(displayedCountries, key = { it.code }) { country ->
                            val isSel = country.code == selectedCountryCode
                            val count = allNotes.count { it.countryCode.equals(country.code, ignoreCase = true) }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSel) c.primary.copy(alpha = 0.18f) else c.surfaceElevated,
                                border = BorderStroke(1.dp, if (isSel) c.primary else c.border),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    selectedCountryCode = country.code
                                    selectedContinentId = country.continentId
                                    globeCenterLat = country.latDeg
                                    globeCenterLon = country.lonDeg
                                },
                            ) {
                                Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${country.nameAr} (${country.code})", style = MaterialTheme.typography.bodySmall, color = c.foreground)
                                    Text("$count", style = MaterialTheme.typography.labelSmall, color = c.success)
                                }
                            }
                        }
                    }
                    selectedCountryCode?.let { code ->
                        val cNotes = SolarAndEarthLogic.filterNotesByCountry(allNotes, code)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("ملاحظات $code (${cNotes.size})", style = MaterialTheme.typography.labelLarge, color = c.success)
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = c.primary.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, c.primary),
                                modifier = Modifier.clickable {
                                    uiScope.launch {
                                        val created = controller.createNewNote(initialTitle = "ملاحظة من ${WorldCountryDirectory.byCode(code)?.nameAr ?: code}")
                                        controller.setNotePlanetAndCountry(DefaultSolarSystem.EARTH_ID, countryCode = code, noteId = created.id)
                                    }
                                },
                            ) {
                                Text("+ ملاحظة هنا", style = MaterialTheme.typography.labelSmall, color = c.primary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            }
                        }
                        cNotes.take(4).forEach { note ->
                            Text(
                                text = "• ${deriveDisplayTitle(note.title, note.content)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.foreground,
                                modifier = Modifier.padding(vertical = 3.dp).clickable { uiScope.launch { controller.openNote(note.id) } },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCustomPlanetDialog) {
        CustomPlanetCreatorDialog(
            nextOrbitDistance = (0.95f + (customPlanets.size * 0.10f)).coerceAtMost(1.38f),
            onDismiss = { showCustomPlanetDialog = false },
            onCreate = { rec ->
                uiScope.launch {
                    controller.repo.upsertCustomPlanet(rec)
                    selectedPlanetId = rec.id
                    controller.postStatusMessage("تم إنشاء كوكب «${rec.nameAr}» في المنظومة")
                }
                showCustomPlanetDialog = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomPlanetCreatorDialog(
    nextOrbitDistance: Float,
    onDismiss: () -> Unit,
    onCreate: (CustomPlanetRecord) -> Unit,
) {
    val c = VaelithDesktopTheme.colors
    var name by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("عالم أفكار مخصّص") }
    var moonName by remember { mutableStateOf("") }
    var selectedHex by remember { mutableStateOf("#A78BFA") }
    var hasRings by remember { mutableStateOf(true) }
    var radiusScale by remember { mutableStateOf(1.1f) }
    var orbitDist by remember { mutableStateOf(nextOrbitDistance) }

    val paletteOptions = listOf("#A78BFA", "#38BDF8", "#34D399", "#F59E0B", "#F472B6", "#FB7185")

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        VaelithGlassCard(
            modifier = Modifier.widthIn(min = 420.dp, max = 560.dp).padding(20.dp),
            containerColor = c.surfaceElevated,
            contentPadding = PaddingValues(20.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("تصميم كوكب وقمر مخصّص", style = MaterialTheme.typography.titleLarge, color = c.foreground)
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "إغلاق", tint = c.muted) }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم الكوكب") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = subtitle, onValueChange = { subtitle = it }, label = { Text("وصف قصير") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = moonName, onValueChange = { moonName = it }, label = { Text("اسم قمر تابع (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(12.dp))
            Text("لون الكوكب والغلاف الجوي:", style = MaterialTheme.typography.labelMedium, color = c.muted)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                paletteOptions.forEach { hex ->
                    val swatch = hexToColor(hex, c.primary)
                    val active = hex == selectedHex
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(if (active) 2.5.dp else 1.dp, if (active) Color.White else c.border, CircleShape)
                            .clickable { selectedHex = hex },
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("حلقات كوكبية (مثل زحل)", style = MaterialTheme.typography.bodyMedium, color = c.foreground)
                Switch(checked = hasRings, onCheckedChange = { hasRings = it })
            }
            Text("حجم الكوكب: ${String.format(java.util.Locale.US, "%.1f", radiusScale)}x", style = MaterialTheme.typography.labelSmall, color = c.muted)
            Slider(value = radiusScale, onValueChange = { radiusScale = it }, valueRange = 0.6f..1.8f)
            Text("مسافة المدار: ${String.format(java.util.Locale.US, "%.2f", orbitDist)} AU", style = MaterialTheme.typography.labelSmall, color = c.muted)
            Slider(value = orbitDist, onValueChange = { orbitDist = it }, valueRange = 0.45f..1.45f)
            Spacer(modifier = Modifier.height(12.dp))
            VaelithPrimaryButton(
                text = "إطلاق الكوكب في المدار",
                icon = Icons.Rounded.Public,
                enabled = name.trim().isNotEmpty(),
                onClick = {
                    val moons = if (moonName.trim().isNotEmpty()) {
                        listOf(
                            SolarMoonDef(
                                id = "moon_${UUID.randomUUID().toString().take(6)}",
                                nameAr = moonName.trim(),
                                subtitleAr = "قمر تابع مخصّص",
                                primaryColorHex = "#E2E8F0",
                                radiusFactor = 0.30f,
                                orbitRadiusFactor = 1.95f,
                                speedFactor = 1.4f,
                            ),
                        )
                    } else {
                        emptyList()
                    }
                    onCreate(
                        CustomPlanetRecord(
                            id = "planet_${UUID.randomUUID().toString().take(6)}",
                            nameAr = name.trim(),
                            subtitleAr = subtitle.trim().ifBlank { "عالم أفكار مخصّص" },
                            primaryColorHex = selectedHex,
                            accentColorHex = selectedHex,
                            atmosphereHex = selectedHex,
                            radiusScale = radiusScale,
                            orbitDistance = orbitDist,
                            hasRings = hasRings,
                            moons = moons,
                        ),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
