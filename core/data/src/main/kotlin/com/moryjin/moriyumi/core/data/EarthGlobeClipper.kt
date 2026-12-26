package com.moryjin.moriyumi.core.data

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * VÆLITH 1.2 «NEON» — Distortion-Free 3D Spherical Continent Projection & Horizon Clipper.
 *
 * Fixes the classic globe-rotation continent distortion bug caused by naively dropping
 * back-hemisphere (`z < 0`) vertices (which leaves jagged chord slashes across the ocean
 * whenever a continent rotates across the Earth's horizon limb).
 *
 * Algorithm (100% pure Kotlin JVM — shared between Android & Windows Desktop):
 * 1. Transform each `(latDeg, lonDeg)` vertex into unit-sphere camera coordinates `(x, y, z)`
 *    where `+z` faces the camera and `x² + y² + z² = 1`.
 * 2. Subdivide long polygon edges (`> 4°`) along great-circle arcs so coastlines follow the
 *    true spherical curvature instead of flat 2D chords.
 * 3. Perform exact Sutherland–Hodgman clipping against the horizon plane `z = 0`.
 * 4. Whenever a polygon exits and re-enters the front hemisphere, smoothly stitch the gap
 *    along the circular horizon limb (`x² + y² = 1`) in 5° steps so filled landmasses hug
 *    the planet's circular silhouette cleanly at every rotation angle.
 */
object EarthGlobeClipper {

    data class Vec3(val x: Float, val y: Float, val z: Float)

    data class ProjectedPoint(val x: Float, val y: Float)

    /**
     * Converts geographic coordinates into camera-space unit sphere coordinates.
     * Matches orthographic projection: screenX = cx + x * radius, screenY = cy - y * radius.
     */
    fun toCameraSpace(
        latDeg: Float,
        lonDeg: Float,
        camLatDeg: Float,
        camLonDeg: Float,
    ): Vec3 {
        val phi = Math.toRadians(latDeg.toDouble())
        val phi0 = Math.toRadians(camLatDeg.toDouble())
        val dLam = Math.toRadians((lonDeg - camLonDeg).toDouble())

        val cosPhi = cos(phi)
        val sinPhi = sin(phi)
        val cosPhi0 = cos(phi0)
        val sinPhi0 = sin(phi0)
        val cosDLam = cos(dLam)
        val sinDLam = sin(dLam)

        val x = (cosPhi * sinDLam).toFloat()
        val y = (cosPhi0 * sinPhi - sinPhi0 * cosPhi * cosDLam).toFloat()
        val z = (sinPhi0 * sinPhi + cosPhi0 * cosPhi * cosDLam).toFloat()
        return Vec3(x, y, z)
    }

    /**
     * Subdivides edges exceeding [maxChordLen] along the unit sphere so continents bend
     * smoothly across the 3D curvature without straight-line pinching.
     */
    private fun subdivideOnSphere(vertices: List<Vec3>, maxChordLen: Float = 0.085f): List<Vec3> {
        if (vertices.size < 3) return vertices
        val out = ArrayList<Vec3>(vertices.size * 2)
        val n = vertices.size
        for (i in 0 until n) {
            val a = vertices[i]
            val b = vertices[(i + 1) % n]
            out.add(a)
            val dx = b.x - a.x
            val dy = b.y - a.y
            val dz = b.z - a.z
            val chord = sqrt(dx * dx + dy * dy + dz * dz)
            if (chord > maxChordLen) {
                val steps = (chord / maxChordLen).toInt().coerceIn(2, 16)
                for (s in 1 until steps) {
                    val t = s.toFloat() / steps.toFloat()
                    val mx = a.x + dx * t
                    val my = a.y + dy * t
                    val mz = a.z + dz * t
                    val len = sqrt(mx * mx + my * my + mz * mz).coerceAtLeast(1e-6f)
                    out.add(Vec3(mx / len, my / len, mz / len))
                }
            }
        }
        return out
    }

    private fun intersectHorizon(a: Vec3, b: Vec3): Vec3 {
        val denom = (a.z - b.z)
        val t = if (kotlin.math.abs(denom) < 1e-6f) 0.5f else (a.z / denom).coerceIn(0f, 1f)
        val ix = a.x + (b.x - a.x) * t
        val iy = a.y + (b.y - a.y) * t
        val r = hypot(ix.toDouble(), iy.toDouble()).toFloat().coerceAtLeast(1e-6f)
        return Vec3(ix / r, iy / r, 0f)
    }

    /**
     * Appends circular horizon limb arc points between two unit points `(exit -> entry)` on `z = 0`,
     * taking the shortest angular arc along the globe silhouette so filled landmasses stay sealed.
     */
    private fun appendHorizonArc(out: MutableList<Vec3>, exitPt: Vec3, entryPt: Vec3) {
        val a0 = atan2(exitPt.y.toDouble(), exitPt.x.toDouble())
        val a1 = atan2(entryPt.y.toDouble(), entryPt.x.toDouble())
        var delta = a1 - a0
        while (delta > PI) delta -= 2.0 * PI
        while (delta < -PI) delta += 2.0 * PI

        val stepRad = Math.toRadians(5.0)
        val steps = (kotlin.math.abs(delta) / stepRad).toInt().coerceIn(1, 36)
        for (s in 1 until steps) {
            val ang = a0 + delta * (s.toDouble() / steps.toDouble())
            out.add(Vec3(cos(ang).toFloat(), sin(ang).toFloat(), 0f))
        }
    }

    /**
     * Projects a closed geographic polygon `List<Pair<latDeg, lonDeg>>` onto the front hemisphere
     * of an orthographic 3D Earth globe centered at `(cx, cy)` with pixel radius [radius].
     *
     * Returns an empty list if the continent is entirely on the far side of the Earth,
     * or a clean closed 2D polygon clipped tightly to the sphere silhouette (`dist <= radius + 0.5px`).
     */
    fun projectAndClipPolygon(
        latLonPolygon: List<Pair<Float, Float>>,
        camLatDeg: Float,
        camLonDeg: Float,
        cx: Float,
        cy: Float,
        radius: Float,
    ): List<ProjectedPoint> {
        if (latLonPolygon.size < 3 || !radius.isFinite() || radius <= 1f) return emptyList()

        // Remove duplicate closing point if present
        val raw = if (
            latLonPolygon.size > 3 &&
            latLonPolygon.first().first == latLonPolygon.last().first &&
            latLonPolygon.first().second == latLonPolygon.last().second
        ) {
            latLonPolygon.dropLast(1)
        } else {
            latLonPolygon
        }

        val camVerts = subdivideOnSphere(
            raw.map { (lat, lon) -> toCameraSpace(lat, lon, camLatDeg, camLonDeg) },
        )

        var anyVisible = false
        var allVisible = true
        for (v in camVerts) {
            if (v.z >= 0f) anyVisible = true else allVisible = false
        }
        if (!anyVisible) return emptyList()

        val clipped: List<Vec3> = if (allVisible) {
            camVerts
        } else {
            // Rotate vertex ring so we start on a visible vertex if possible, ensuring
            // exit->entry horizon stitching captures even wrap-around crossings cleanly.
            val firstVisIdx = camVerts.indexOfFirst { it.z >= 0f }.coerceAtLeast(0)
            val ordered = ArrayList<Vec3>(camVerts.size)
            for (i in camVerts.indices) {
                ordered.add(camVerts[(firstVisIdx + i) % camVerts.size])
            }

            val result = ArrayList<Vec3>(ordered.size + 16)
            var lastExitOnHorizon: Vec3? = null
            val n = ordered.size

            for (i in 0 until n) {
                val curr = ordered[i]
                val next = ordered[(i + 1) % n]
                val currIn = curr.z >= 0f
                val nextIn = next.z >= 0f

                when {
                    currIn && nextIn -> {
                        if (result.isEmpty()) result.add(curr)
                        result.add(next)
                    }
                    currIn && !nextIn -> {
                        if (result.isEmpty()) result.add(curr)
                        val exitPt = intersectHorizon(curr, next)
                        result.add(exitPt)
                        lastExitOnHorizon = exitPt
                    }
                    !currIn && nextIn -> {
                        val entryPt = intersectHorizon(curr, next)
                        val exitPt = lastExitOnHorizon
                        if (exitPt != null) {
                            appendHorizonArc(result, exitPt, entryPt)
                            lastExitOnHorizon = null
                        }
                        result.add(entryPt)
                        result.add(next)
                    }
                    else -> {
                        // Both behind horizon
                    }
                }
            }
            result
        }

        if (clipped.size < 3) return emptyList()
        return clipped.map { v ->
            ProjectedPoint(
                x = cx + v.x * radius,
                y = cy - v.y * radius,
            )
        }
    }
}
