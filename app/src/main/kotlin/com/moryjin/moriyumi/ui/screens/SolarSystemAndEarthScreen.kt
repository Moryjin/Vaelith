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
import androidx.compose.material.icons.rounded.Hub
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

private enum class CelestialStage { ORRERY, PLANET_DETAIL }

/**
 * VÆLITH 1.0 «رين» (Ren) — Realistic 3D Solar System Orrery + Earth Continents + Moons + Custom Resizable Planets:
 * - Kepler's 3rd Law realistic orbital velocities + 3D Z-sorted orbiting moons
 * - 3-stage Interplanetary Space Flight (~950ms Star-Streak Parallax) between planets & moons
 * - Van Wijk & Nuij + Great-Circle SLERP smooth flight between Continents & coordinate pins on Earth
 * - Offline Vector Continents (country labels removed; legacy countryCode notes silently resolve to coordinates)
 * - Pin & Transfer notes between ANY planet, moon, or Earth coordinate + Create & Resize custom planets
 */
@Composable
fun SolarSystemAndEarthScreen(
    vm: MoriyumiViewModel,
    onOpenDrawer: () -> Unit,
    onOpenNote: (String) -> Unit,
    onOpenKnowledgeGraph: (() -> Unit)? = null,
) {
    val c = MoriyumiTheme.colors
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val notes by vm.activeNotes.collectAsState()
    val settings by vm.settings.collectAsState()
    val customPlanets by vm.customPlanets.collectAsState()
    val planets = remember(customPlanets) { DefaultSolarSystem.mergeWithCustom(customPlanets) }

    val noteCountsByPlanet = remember(notes) { SolarWorldKeplerEngine.groupNoteCountsByPlanet(notes) }
    val earthNotePins = remember(notes) {
        val nowMs = System.currentTimeMillis()
        notes.asSequence()
            .filter {
                !it.isTrashed &&
                    !it.isSecretLocked &&
                    (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs &&
                    it.planetId == DefaultSolarSystem.EARTH_ID &&
                    it.moonId == null
            }
            .mapNotNull { n -> SolarWorldKeplerEngine.resolveEarthCoordinates(n)?.let { n to it } }
            .toList()
    }
    val earthNoteArcs = remember(notes) {
        val nowMs = System.currentTimeMillis()
        SolarWorldKeplerEngine.computeEarthNoteArcs(
            notes.filter { !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs },
        )
    }

    var stage by remember { mutableStateOf(CelestialStage.ORRERY) }
    var activePlanetId by remember { mutableStateOf(DefaultSolarSystem.EARTH_ID) }
    var activeMoonId by remember { mutableStateOf<String?>(null) }
    var focusedEarthNoteId by remember { mutableStateOf<String?>(null) }

    // Orbital Time Controls (Kepler simulation) — persisted in settings.solarSpeedMultiplier
    var orbitsRunning by remember { mutableStateOf(true) }
    var timeSpeed by remember(settings.solarSpeedMultiplier) { mutableFloatStateOf(settings.solarSpeedMultiplier) }
    var simElapsedSec by remember { mutableFloatStateOf(0f) }
    var orreryTilt by remember { mutableFloatStateOf(0.48f) }
    var orreryZoom by remember { mutableFloatStateOf(1f) }

    // Interplanetary Star-Streak Space Travel animation state
    val travelAnim = remember { Animatable(0f) }
    var travelBannerText by remember { mutableStateOf<String?>(null) }

    // Earth 3D Globe camera state (Great-Circle SLERP + Van Wijk altitude curve)
    var globeLatDeg by remember { mutableFloatStateOf(28f) }
    var globeLonDeg by remember { mutableFloatStateOf(30f) }
    var globeZoom by remember { mutableFloatStateOf(1.06f) }
    var flightTrailFrom by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var flightTrailTo by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    val flyAnim = remember { Animatable(1f) }

    var showCreatePlanetDialog by remember { mutableStateOf(false) }
    var showResizeDialog by remember { mutableStateOf(false) }
    var transferNoteTarget by remember { mutableStateOf<NoteItem?>(null) }

    val activePlanet = planets.firstOrNull { it.id == activePlanetId } ?: planets.first { it.isEarth }
    val activeMoon = activePlanet.moons.firstOrNull { it.id == activeMoonId }

    // Deterministic procedural starfield (120 layered stars)
    val stars = remember {
        List(120) { i ->
            val sx = ((i * 73 + 17) % 1000) / 1000f
            val sy = ((i * 197 + 43) % 1000) / 1000f
            val depth = 0.35f + ((i * 31) % 65) / 100f
            Triple(sx, sy, depth)
        }
    }

    // Frame-paced orbital clock (respects reduceMotion)
    LaunchedEffect(orbitsRunning, timeSpeed, reduceMotion) {
        if (!orbitsRunning || reduceMotion) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val dt = ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    simElapsedSec += dt * timeSpeed
                }
                lastNs = ns
            }
        }
    }

    fun travelToPlanet(planet: SolarPlanetDef, moon: SolarMoonDef? = null) {
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val label = if (moon != null) trf("جارٍ الانتقال إلى قمر %1\$s...", tr(moon.nameAr)) else trf("جارٍ الانتقال إلى %1\$s...", tr(planet.nameAr))
            travelBannerText = label
            try {
                if (!reduceMotion) {
                    travelAnim.snapTo(0f)
                    travelAnim.animateTo(0.5f, tween(340, easing = FastOutSlowInEasing))
                    activePlanetId = planet.id
                    activeMoonId = moon?.id
                    focusedEarthNoteId = null
                    stage = CelestialStage.PLANET_DETAIL
                    travelAnim.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
                    travelAnim.snapTo(0f)
                } else {
                    activePlanetId = planet.id
                    activeMoonId = moon?.id
                    focusedEarthNoteId = null
                    stage = CelestialStage.PLANET_DETAIL
                }
            } finally {
                travelBannerText = null
            }
        }
    }

    fun flyEarthTo(targetLat: Float, targetLon: Float, targetZoom: Float = 1.16f, noteId: String? = null) {
        scope.launch {
            val fromLat = globeLatDeg
            val fromLon = globeLonDeg
            val dist = SolarWorldKeplerEngine.angularDistanceRad(fromLat, fromLon, targetLat, targetLon)
            flightTrailFrom = fromLat to fromLon
            flightTrailTo = targetLat to targetLon
            focusedEarthNoteId = noteId
            if (reduceMotion) {
                globeLatDeg = targetLat
                globeLonDeg = targetLon
                globeZoom = targetZoom
                flyAnim.snapTo(1f)
                return@launch
            }
            val durationMs = (540 + (dist / PI.toFloat()) * 620).toInt().coerceIn(520, 1180)
            flyAnim.snapTo(0f)
            flyAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMs, easing = FastOutSlowInEasing),
            ) {
                val pt = SolarWorldKeplerEngine.greatCircleInterpolate(fromLat, fromLon, targetLat, targetLon, value)
                globeLatDeg = pt.latDeg
                globeLonDeg = pt.lonDeg
                globeZoom = SolarWorldKeplerEngine.vanWijkAltitudeZoomFactor(dist, value, baseZoom = targetZoom)
            }
            globeLatDeg = targetLat
            globeLonDeg = targetLon
            globeZoom = targetZoom
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    // Filtered notes for current celestial body (Moon or Planet) — strictly excludes secret & sealed Time Capsule notes
    val bodyNotes = remember(notes, activePlanetId, activeMoonId, stage) {
        val nowMs = System.currentTimeMillis()
        val active = notes.filter {
            !it.isTrashed &&
                !it.isSecretLocked &&
                !it.isLockedContentUnavailable &&
                (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
        }
        when {
            stage == CelestialStage.ORRERY -> active.take(6)
            activeMoonId != null -> active.filter { it.planetId == activePlanetId && it.moonId == activeMoonId }
            else -> active.filter { it.planetId == activePlanetId && it.moonId == null }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(VaelithPrimitives.Obsidian950, VaelithPrimitives.Obsidian900, VaelithPrimitives.Midnight800),
                ),
            ),
    ) {
        // ==================== MAIN 3D CELESTIAL CANVAS ====================
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(stage, activePlanetId) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        if (stage == CelestialStage.ORRERY) {
                            orreryTilt = (orreryTilt + dragAmount.y * 0.002f).coerceIn(0.24f, 0.88f)
                        } else {
                            globeLonDeg = ((globeLonDeg - dragAmount.x * 0.32f + 540f) % 360f) - 180f
                            globeLatDeg = (globeLatDeg + dragAmount.y * 0.28f).coerceIn(-75f, 75f)
                        }
                    }
                }
                .pointerInput(stage, activePlanetId, activeMoon?.id, planets, earthNotePins) {
                    detectTapGestures { tap ->
                        val cx = size.width * 0.5f
                        val cy = size.height * 0.42f
                        if (stage == CelestialStage.ORRERY) {
                            val maxDist = planets.maxOfOrNull { it.orbitDistance }?.coerceAtLeast(1f) ?: 1f
                            val maxOrbit = (min(size.width, size.height) * 0.44f * orreryZoom) / maxDist
                            val hit = planets.minByOrNull { p ->
                                val pos = SolarWorldKeplerEngine.planetPosition2D(p, simElapsedSec, maxOrbit, orreryTilt)
                                hypot(tap.x - (cx + pos.x), tap.y - (cy + pos.y))
                            }
                            if (hit != null) {
                                val pos = SolarWorldKeplerEngine.planetPosition2D(hit, simElapsedSec, maxOrbit, orreryTilt)
                                if (hypot(tap.x - (cx + pos.x), tap.y - (cy + pos.y)) < 68f) {
                                    travelToPlanet(hit)
                                }
                            }
                        } else if (activePlanet.isEarth && activeMoon == null) {
                            // Hit-test front-hemisphere Earth note pins by coordinates
                            val radius = min(size.width, size.height) * 0.30f * globeZoom * activePlanet.radiusScale.coerceIn(0.75f, 1.35f)
                            val hitPin = earthNotePins.mapNotNull { (note, coord) ->
                                val proj = projectGeo3D(coord.latDeg, coord.lonDeg, globeLatDeg, globeLonDeg, cx, cy, radius)
                                if (proj.z > 0.05f) {
                                    Triple(note, coord, hypot(tap.x - proj.x, tap.y - proj.y))
                                } else null
                            }.minByOrNull { it.third }
                            if (hitPin != null && hitPin.third < 56f) {
                                flyEarthTo(hitPin.second.latDeg, hitPin.second.lonDeg, targetZoom = 1.24f, noteId = hitPin.first.id)
                            }
                        } else if (activeMoon == null && activePlanet.moons.isNotEmpty()) {
                            // Hit-test front-side orbiting moons using the same viewport-clamped orbit radius as rendering
                            val hostR = (min(size.width, size.height) * 0.29f * globeZoom * activePlanet.radiusScale.coerceIn(0.65f, 1.45f))
                                .coerceIn(70f, min(size.width, size.height) * 0.41f)
                            val maxFactor = activePlanet.moons.maxOfOrNull { it.orbitRadiusFactor }?.coerceAtLeast(1.2f) ?: 1.5f
                            val moonOrbitBase = min(hostR, (size.width * 0.42f) / maxFactor)
                            val hitMoon = activePlanet.moons.firstOrNull { m ->
                                val mp = SolarWorldKeplerEngine.moonPosition3D(m, simElapsedSec, moonOrbitBase)
                                mp.dz >= 0f && hypot(tap.x - (cx + mp.dx), tap.y - (cy + mp.dy)) < 54f
                            }
                            if (hitMoon != null) travelToPlanet(activePlanet, hitMoon)
                        }
                    }
                },
        ) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.42f
            val warpIntensity = sin(travelAnim.value * PI.toFloat()).coerceIn(0f, 1f)

            // 1. Multi-Depth Starfield & Warp Star-Streaks during Space Travel
            drawStarfieldWithWarp(stars, warpIntensity, simElapsedSec)

            if (stage == CelestialStage.ORRERY) {
                val maxDist = planets.maxOfOrNull { it.orbitDistance }?.coerceAtLeast(1f) ?: 1f
                val maxOrbit = (min(size.width, size.height) * 0.44f * orreryZoom) / maxDist
                // Draw Elliptical Orbits
                planets.filterNot { it.isSun }.forEach { planet ->
                    val a = planet.orbitDistance * maxOrbit
                    val b = a * sqrt((1f - planet.eccentricity * planet.eccentricity).coerceIn(0.3f, 1f)) * orreryTilt
                    val shift = a * planet.eccentricity * 0.45f
                    drawOval(
                        color = parseHexColor(planet.atmosphereHex, Color(0xFF7BE3FF)).copy(alpha = 0.22f),
                        topLeft = Offset(cx - a - shift, cy - b),
                        size = Size(a * 2f, b * 2f),
                        style = Stroke(width = 1.6f),
                    )
                }

                // Draw Sun & Planets sorted by Y depth (front/back realism!)
                val positioned = planets.map { p ->
                    val pos = SolarWorldKeplerEngine.planetPosition2D(p, simElapsedSec, maxOrbit, orreryTilt)
                    p to Offset(cx + pos.x, cy + pos.y)
                }.sortedBy { it.second.y }

                positioned.forEach { (planet, center) ->
                    val r = (15f * planet.effectiveRadius * orreryZoom).coerceIn(8f, 44f)
                    drawCinematicPlanetBody(planet, center, r, simElapsedSec, showMoonsInMini = true)
                    val count = noteCountsByPlanet[planet.id] ?: 0
                    val label = if (count > 0) "${tr(planet.nameAr)} ($count)" else tr(planet.nameAr)
                    drawArabicLabel(label, center.x, center.y + r + 24f, Color(0xFFE6F2FF), 26f)
                }
            } else {
                // ==================== PLANET / EARTH / MOON DETAIL VIEW ====================
                val scalePulse = 1f - 0.18f * warpIntensity
                val hostRadius = (min(size.width, size.height) * 0.29f * globeZoom * activePlanet.radiusScale.coerceIn(0.65f, 1.45f) * scalePulse)
                    .coerceIn(70f, min(size.width, size.height) * 0.41f)

                if (activeMoon != null) {
                    // Focused Moon Surface View
                    val moonCol = parseHexColor(activeMoon.primaryColorHex, Color(0xFFE2E8F0))
                    drawMoonHero(Offset(cx, cy), hostRadius * 0.78f, moonCol, tr(activeMoon.nameAr))
                } else {
                    val maxMoonFactor = activePlanet.moons.maxOfOrNull { it.orbitRadiusFactor }?.coerceAtLeast(1.2f) ?: 1.5f
                    val moonOrbitBase = min(hostRadius, (size.width * 0.42f) / maxMoonFactor)

                    // Back-side orbiting moons (z < 0)
                    activePlanet.moons.forEach { moon ->
                        val mp = SolarWorldKeplerEngine.moonPosition3D(moon, simElapsedSec, moonOrbitBase)
                        if (mp.dz < 0f) {
                            drawOrbitingMoon(Offset(cx + mp.dx, cy + mp.dy), (hostRadius * moon.radiusFactor).coerceIn(10f, 24f), moon)
                        }
                    }

                    if (activePlanet.isEarth) {
                        drawCinematicEarthWithContinents(
                            center = Offset(cx, cy),
                            radius = hostRadius,
                            camLatDeg = globeLatDeg,
                            camLonDeg = globeLonDeg,
                            earthNotePins = earthNotePins,
                            focusedNoteId = focusedEarthNoteId,
                            earthNoteArcs = earthNoteArcs,
                            flightFrom = flightTrailFrom,
                            flightTo = flightTrailTo,
                            flightProgress = flyAnim.value,
                            phaseSec = simElapsedSec,
                        )
                    } else {
                        drawCinematicPlanetBody(activePlanet, Offset(cx, cy), hostRadius, simElapsedSec, showMoonsInMini = false)
                    }

                    // Front-side orbiting moons (z >= 0) — clamped safely inside horizontal viewport margins
                    activePlanet.moons.forEach { moon ->
                        val mp = SolarWorldKeplerEngine.moonPosition3D(moon, simElapsedSec, moonOrbitBase)
                        if (mp.dz >= 0f) {
                            val mr = (hostRadius * moon.radiusFactor).coerceIn(11f, 26f)
                            val clampedX = (cx + mp.dx).coerceIn(mr + 54f, size.width - mr - 54f)
                            val mc = Offset(clampedX, cy + mp.dy)
                            drawOrbitingMoon(mc, mr, moon)
                            drawArabicLabel("🌙 ${tr(moon.nameAr)}", mc.x, mc.y + mr + 22f, Color(0xFFCBD5E1), 24f)
                        }
                    }
                }
            }
        }

        // ==================== TOP GLASS HUD HEADER ====================
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = VaelithPrimitives.Midnight800.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, VaelithPrimitives.Violet400.copy(alpha = 0.35f)),
                    ) {
                        IconButton(
                            onClick = {
                                when {
                                    activeMoonId != null -> activeMoonId = null
                                    stage == CelestialStage.PLANET_DETAIL -> stage = CelestialStage.ORRERY
                                    else -> onOpenDrawer()
                                }
                            },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = if (stage == CelestialStage.ORRERY) Icons.Rounded.Menu else Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = tr("رجوع / القائمة"),
                                tint = VaelithPrimitives.Platinum200,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                stage == CelestialStage.ORRERY -> tr("المجموعة الشمسية")
                                activeMoon != null -> trf("قمر %1\$s (%2\$s)", tr(activeMoon.nameAr), tr(activePlanet.nameAr))
                                activePlanet.isEarth -> tr("كوكب الأرض · القارات")
                                else -> trf("كوكب %1\$s", tr(activePlanet.nameAr))
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = VaelithPrimitives.Ivory100,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (stage == CelestialStage.ORRERY) tr("مدارات كبلر · انقر أي كوكب للانتقال إليه")
                            else activeMoon?.subtitleAr?.let { tr(it) } ?: tr(activePlanet.subtitleAr),
                            style = MaterialTheme.typography.labelSmall,
                            color = VaelithPrimitives.Platinum400,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (onOpenKnowledgeGraph != null) {
                        GlassCircleHudBtn(
                            icon = Icons.Rounded.Hub,
                            desc = tr("شبكة الروابط"),
                            onClick = onOpenKnowledgeGraph,
                        )
                    }
                    if (stage == CelestialStage.ORRERY) {
                        GlassCircleHudBtn(
                            icon = if (orbitsRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            desc = tr("تشغيل/إيقاف المدار"),
                            onClick = { orbitsRunning = !orbitsRunning },
                        )
                        GlassCircleHudBtn(
                            icon = Icons.Rounded.Add,
                            desc = tr("إضافة كوكب جديد"),
                            onClick = { showCreatePlanetDialog = true },
                        )
                    } else {
                        GlassCircleHudBtn(
                            icon = Icons.Rounded.Tune,
                            desc = tr("تغيير حجم الكوكب"),
                            onClick = { showResizeDialog = true },
                        )
                    }
                }
            }

            // Space-Travel Telemetry Banner
            AnimatedVisibility(visible = travelBannerText != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = VaelithPrimitives.Midnight800.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, VaelithPrimitives.Violet400.copy(alpha = 0.55f)),
                ) {
                    Text(
                        text = travelBannerText.orEmpty(),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = VaelithPrimitives.Violet300,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }

            // Quick Continent Flight Bar when inside Earth
            if (stage == CelestialStage.PLANET_DETAIL && activePlanet.isEarth && activeMoon == null) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(WorldCountryDirectory.CONTINENTS) { cont ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = VaelithPrimitives.Midnight800.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, VaelithPrimitives.Midnight600),
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                flyEarthTo(cont.centerLatDeg, cont.centerLonDeg, targetZoom = cont.zoomScale, noteId = null)
                            },
                        ) {
                            Text(
                                text = tr(cont.nameAr),
                                style = MaterialTheme.typography.labelSmall,
                                color = VaelithPrimitives.Platinum200,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            // Direct Planet/Moon Space-Travel Quick Bar
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(planets) { p ->
                    val isCurrent = stage == CelestialStage.PLANET_DETAIL && activePlanet.id == p.id && activeMoon == null
                    val cnt = noteCountsByPlanet[p.id] ?: 0
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isCurrent) VaelithPrimitives.Violet400.copy(alpha = 0.22f) else VaelithPrimitives.Obsidian850.copy(alpha = 0.82f),
                        border = BorderStroke(1.dp, if (isCurrent) VaelithPrimitives.Violet400 else VaelithPrimitives.Midnight600.copy(alpha = 0.7f)),
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { travelToPlanet(p) },
                    ) {
                        Text(
                            text = if (cnt > 0) "${tr(p.nameAr)} · $cnt" else tr(p.nameAr),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isCurrent) VaelithPrimitives.Violet300 else VaelithPrimitives.Platinum200,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        // ==================== BOTTOM ARCHITECTURAL DOCK SHEET ====================
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = VaelithPrimitives.Obsidian900.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, VaelithPrimitives.Midnight600),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 76.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Orbital Speed Controls in Orrery OR Active Planet Action Bar
                if (stage == CelestialStage.ORRERY) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(trf("سرعة الدورة الفلكية: %1\$sx", String.format(java.util.Locale.US, "%.2f", timeSpeed)), style = MaterialTheme.typography.labelMedium, color = VaelithPrimitives.Platinum200)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(com.moryjin.moriyumi.core.model.SolarSpeedPreset.entries) { preset ->
                                val active = kotlin.math.abs(timeSpeed - preset.multiplier) < 0.02f
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) VaelithPrimitives.Violet400.copy(alpha = 0.24f) else VaelithPrimitives.Midnight800,
                                    border = BorderStroke(1.dp, if (active) VaelithPrimitives.Violet400 else VaelithPrimitives.Midnight600),
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                        timeSpeed = preset.multiplier
                                        vm.setSolarSpeedMultiplier(preset.multiplier)
                                    },
                                ) {
                                    Text(preset.label, fontSize = 11.sp, color = VaelithPrimitives.Platinum50, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                                }
                            }
                        }
                    }
                } else {
                    // Moons Quick Switcher inside any planet
                    if (activePlanet.moons.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (activeMoon == null) VaelithPrimitives.Violet400.copy(alpha = 0.22f) else VaelithPrimitives.Midnight800,
                                    border = BorderStroke(1.dp, if (activeMoon == null) VaelithPrimitives.Violet400 else VaelithPrimitives.Midnight600),
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { activeMoonId = null },
                                ) {
                                    Text(tr(activePlanet.nameAr), style = MaterialTheme.typography.labelSmall, color = VaelithPrimitives.Platinum50, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                                }
                            }
                            items(activePlanet.moons) { m ->
                                val isCur = activeMoon?.id == m.id
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isCur) VaelithPrimitives.Violet400.copy(alpha = 0.22f) else VaelithPrimitives.Midnight800,
                                    border = BorderStroke(1.dp, if (isCur) VaelithPrimitives.Violet300 else VaelithPrimitives.Midnight600),
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { travelToPlanet(activePlanet, m) },
                                ) {
                                    val moonChipLabel = if (m.nameAr == "القمر") tr(m.nameAr) else trf("قمر %1\$s", tr(m.nameAr))
                                    Text(moonChipLabel, style = MaterialTheme.typography.labelSmall, color = VaelithPrimitives.Platinum200, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    activeMoon != null -> if (activeMoon.nameAr == "القمر") trf("ملاحظات %1\$s (%2\$s)", tr(activeMoon.nameAr), bodyNotes.size) else trf("ملاحظات قمر %1\$s (%2\$s)", tr(activeMoon.nameAr), bodyNotes.size)
                                    else -> trf("ملاحظات %1\$s (%2\$s)", tr(activePlanet.nameAr), bodyNotes.size)
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = VaelithPrimitives.Ivory100,
                            )
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    val id = vm.createNoteForCelestialLocation(
                                        planetId = activePlanet.id,
                                        moonId = activeMoon?.id,
                                        countryCode = null,
                                        geoLat = if (activePlanet.isEarth && activeMoon == null) globeLatDeg else null,
                                        geoLon = if (activePlanet.isEarth && activeMoon == null) globeLonDeg else null,
                                    )
                                    onOpenNote(id)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = VaelithPrimitives.Violet400, contentColor = VaelithPrimitives.Obsidian900),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = tr("ملاحظة هنا"),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    if (bodyNotes.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(bodyNotes.take(8), key = { it.id }) { note ->
                                val isFocused = focusedEarthNoteId == note.id
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isFocused) VaelithPrimitives.Violet400.copy(alpha = 0.18f) else VaelithPrimitives.Midnight800,
                                    border = BorderStroke(1.dp, if (isFocused) VaelithPrimitives.Violet400 else VaelithPrimitives.Midnight600),
                                    modifier = Modifier.width(190.dp).clip(RoundedCornerShape(14.dp)).clickable { onOpenNote(note.id) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        val isSealedCapsule = (note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > System.currentTimeMillis()
                                        Text(
                                            text = when {
                                                note.isSecretLocked -> tr("ملاحظة سرّية")
                                                isSealedCapsule -> note.title.ifBlank { tr("كبسولة زمنية مختومة") }
                                                else -> deriveDisplayTitle(note.title, note.content)
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = VaelithPrimitives.Platinum50,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(
                                            onClick = { transferNoteTarget = note },
                                            modifier = Modifier.size(26.dp),
                                        ) {
                                            Icon(Icons.Rounded.SwapHoriz, contentDescription = tr("نقل لكوكب/قمر"), tint = VaelithPrimitives.Violet300, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ==================== DIALOG 1: CREATE CUSTOM PLANET ====================
    if (showCreatePlanetDialog) {
        CreateCustomPlanetDialog(
            onCreate = { rec ->
                vm.saveCustomPlanet(rec)
                showCreatePlanetDialog = false
            },
            onDismiss = { showCreatePlanetDialog = false },
        )
    }

    // ==================== DIALOG 2: RESIZE ACTIVE PLANET ====================
    if (showResizeDialog) {
        var scaleDraft by remember(activePlanet.id) { mutableFloatStateOf(activePlanet.radiusScale) }
        Dialog(onDismissRequest = { showResizeDialog = false }) {
            Surface(shape = RoundedCornerShape(24.dp), color = c.surface, border = BorderStroke(1.dp, c.primary.copy(alpha = 0.5f))) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(trf("🪐 حجم كوكب %1\$s", tr(activePlanet.nameAr)), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                    Text(trf("الحجم الحالي: %1\$sx", "%.2f".format(scaleDraft)), color = c.primary)
                    Slider(value = scaleDraft, onValueChange = { scaleDraft = it }, valueRange = 0.5f..2.2f)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        if (activePlanet.isCustom) {
                            TextButton(
                                onClick = {
                                    vm.deleteCustomPlanet(activePlanet.id)
                                    activeMoonId = null
                                    activePlanetId = DefaultSolarSystem.EARTH_ID
                                    focusedEarthNoteId = null
                                    stage = CelestialStage.ORRERY
                                    showResizeDialog = false
                                },
                            ) { Text(tr("حذف الكوكب"), color = c.error) }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(onClick = { showResizeDialog = false }) { Text(tr("إلغاء"), color = c.muted) }
                        Button(
                            onClick = {
                                vm.resizePlanet(activePlanet.id, scaleDraft)
                                showResizeDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                        ) { Text(tr("حفظ الحجم"), fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }

    // ==================== DIALOG 3: TRANSFER NOTE BETWEEN PLANETS / MOONS ====================
    val movingNote = transferNoteTarget
    if (movingNote != null) {
        Dialog(onDismissRequest = { transferNoteTarget = null }) {
            Surface(shape = RoundedCornerShape(24.dp), color = c.surface, border = BorderStroke(1.dp, c.primary.copy(alpha = 0.5f))) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val movingSealed = (movingNote.timeCapsuleUnlockAtMs ?: 0L) > System.currentTimeMillis()
                    val transferTitle = when {
                        movingNote.isSecretLocked -> tr("ملاحظة سرّية")
                        movingSealed -> movingNote.title.ifBlank { tr("كبسولة زمنية مختومة") }
                        else -> deriveDisplayTitle(movingNote.title, movingNote.content)
                    }
                    Text(trf("🚀 نقل «%1\$s»", transferTitle), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                    LazyColumn(modifier = Modifier.height(300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(planets) { p ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = c.surfaceTint.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                    vm.moveNoteToCelestialBody(movingNote.id, p.id, null, null, null, null)
                                    transferNoteTarget = null
                                },
                            ) {
                                Text("🪐 ${tr(p.nameAr)}", color = c.foreground, modifier = Modifier.padding(11.dp))
                            }
                            p.moons.forEach { m ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = c.background.copy(alpha = 0.4f),
                                    modifier = Modifier.fillMaxWidth().padding(start = 18.dp, top = 4.dp).clip(RoundedCornerShape(10.dp)).clickable {
                                        vm.moveNoteToCelestialBody(movingNote.id, p.id, m.id, null, null, null)
                                        transferNoteTarget = null
                                    },
                                ) {
                                    Text("🌙 ${tr(m.nameAr)} (${tr(p.nameAr)})", color = c.secondary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(9.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

