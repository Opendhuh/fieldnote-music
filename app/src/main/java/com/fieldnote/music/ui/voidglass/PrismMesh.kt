package com.fieldnote.music.ui.voidglass

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Seeded shattered-glass layout with layered scale, slant, and depth overlap. No vertex updates while playing. */
internal object PrismMesh {
    const val PERIOD_MS = 48_000.0
    const val STRIDE = 18
    const val MAX_COVERS = 12
    const val WRAP = 2.76

    fun phase(ms: Double): Float {
        val wrapped = ms % PERIOD_MS
        return ((if (wrapped < 0) wrapped + PERIOD_MS else wrapped) / PERIOD_MS).toFloat()
    }

    private data class Point(val x: Double, val y: Double)

    private enum class Tier { HERO, MID, SLIVER }

    private data class Spec(
        val x: Double,
        val y: Double,
        val rx: Double,
        val ry: Double,
        val tiltDeg: Double,
        val sides: Int,
        val depth: Double,
        val slot: Int,
        val tier: Tier,
    )

    private class Face(
        val depth: Double,
        val corners: List<Point>,
        val attributes: FloatArray,
    )

    fun vertices(): FloatBuffer {
        // Coordinates live in a 1000 x 2100 reference viewport with a 1380-unit horizontal wrap.
        // Arranged as three shattered tiers (7 hero facets, 11 mid splinters, 16 sharp slivers)
        // with staggered heights, dramatic scale contrast, intentional breathing pockets, and depth overlap.
        val specs = listOf(
            // --- Hero facets (7): large asymmetric 4-5 sided anchor panes ---
            Spec(110.0, 290.0, 215.0, 265.0, -14.0, 5, 0.78, 0, Tier.HERO),
            Spec(795.0, 240.0, 195.0, 250.0, 17.0, 4, 0.68, 2, Tier.HERO),
            Spec(465.0, 760.0, 235.0, 295.0, -11.0, 5, 0.88, 0, Tier.HERO),
            Spec(1135.0, 710.0, 205.0, 260.0, 19.0, 4, 0.72, 3, Tier.HERO),
            Spec(185.0, 1340.0, 220.0, 275.0, 15.0, 5, 0.82, 1, Tier.HERO),
            Spec(855.0, 1460.0, 210.0, 265.0, -18.0, 4, 0.74, 4, Tier.HERO),
            Spec(520.0, 1920.0, 200.0, 245.0, 12.0, 5, 0.66, 5, Tier.HERO),

            // --- Mid splinters (11): sharp triangles & skewed polygons clustering/overlapping around heroes ---
            Spec(345.0, 145.0, 145.0, 88.0, 31.0, 3, 0.54, 6, Tier.MID),
            Spec(1055.0, 185.0, 160.0, 96.0, -34.0, 4, 0.44, 7, Tier.MID),
            Spec(635.0, 475.0, 150.0, 92.0, 26.0, 3, 0.84, 8, Tier.MID),
            Spec(190.0, 660.0, 170.0, 102.0, -28.0, 4, 0.48, 2, Tier.MID),
            Spec(925.0, 945.0, 165.0, 95.0, 37.0, 3, 0.60, 9, Tier.MID),
            Spec(375.0, 1075.0, 155.0, 86.0, -41.0, 4, 0.38, 10, Tier.MID),
            Spec(1255.0, 1140.0, 160.0, 98.0, 24.0, 5, 0.76, 11, Tier.MID),
            Spec(675.0, 1190.0, 140.0, 82.0, -33.0, 3, 0.52, 1, Tier.MID),
            Spec(425.0, 1585.0, 175.0, 94.0, 29.0, 4, 0.62, 6, Tier.MID),
            Spec(1140.0, 1715.0, 155.0, 92.0, -36.0, 3, 0.46, 3, Tier.MID),
            Spec(95.0, 1895.0, 165.0, 90.0, 22.0, 4, 0.80, 7, Tier.MID),

            // --- Sharp slivers (16): deep void background fragments + razor foreground flyers ---
            Spec(545.0, 95.0, 128.0, 36.0, -52.0, 3, 0.24, 4, Tier.SLIVER),
            Spec(1275.0, 355.0, 112.0, 32.0, 48.0, 3, 0.94, 5, Tier.SLIVER),
            Spec(265.0, 425.0, 136.0, 42.0, 61.0, 4, 0.92, 0, Tier.SLIVER),
            Spec(975.0, 490.0, 108.0, 30.0, -44.0, 3, 0.22, 8, Tier.SLIVER),
            Spec(55.0, 515.0, 96.0, 28.0, 39.0, 3, 0.30, 9, Tier.SLIVER),
            Spec(715.0, 740.0, 142.0, 38.0, -58.0, 3, 0.96, 1, Tier.SLIVER),
            Spec(315.0, 895.0, 118.0, 34.0, 46.0, 4, 0.28, 10, Tier.SLIVER),
            Spec(1185.0, 920.0, 105.0, 30.0, -64.0, 3, 0.20, 2, Tier.SLIVER),
            Spec(555.0, 1015.0, 132.0, 36.0, 54.0, 3, 0.98, 11, Tier.SLIVER),
            Spec(75.0, 1125.0, 122.0, 34.0, -37.0, 4, 0.90, 6, Tier.SLIVER),
            Spec(1030.0, 1270.0, 146.0, 40.0, 43.0, 3, 0.26, 7, Tier.SLIVER),
            Spec(320.0, 1425.0, 110.0, 30.0, -68.0, 3, 0.95, 3, Tier.SLIVER),
            Spec(720.0, 1655.0, 134.0, 36.0, 51.0, 4, 0.18, 4, Tier.SLIVER),
            Spec(1290.0, 1520.0, 102.0, 28.0, -49.0, 3, 0.89, 8, Tier.SLIVER),
            Spec(965.0, 1965.0, 138.0, 38.0, 35.0, 3, 0.32, 5, Tier.SLIVER),
            Spec(295.0, 2045.0, 116.0, 32.0, -56.0, 4, 0.93, 9, Tier.SLIVER),
        )

        var seed = 877L
        fun rnd(): Double {
            seed = (1_664_525L * seed + 1_013_904_223L) and 0xffff_ffffL
            return seed / 4_294_967_296.0
        }

        fun buildPolygon(spec: Spec): List<Point> {
            val n = spec.sides
            val angles = DoubleArray(n)
            // Generate irregular angular spacings while keeping convex, crisp facet edges.
            val step = 2.0 * PI / n
            val jitterScale = when (spec.tier) {
                Tier.HERO -> 0.26
                Tier.MID -> 0.34
                Tier.SLIVER -> 0.38
            }
            val startAngle = rnd() * 2.0 * PI
            for (i in 0 until n) {
                angles[i] = startAngle + i * step + (rnd() - 0.5) * step * jitterScale
            }
            angles.sort()

            val rotRad = Math.toRadians(spec.tiltDeg)
            val cosR = cos(rotRad)
            val sinR = sin(rotRad)

            // Raw vertices in isotropic pixel space (y-up) so rotation never skews aspect ratio.
            val raw = ArrayList<Point>(n)
            for (i in 0 until n) {
                val a = angles[i]
                // Asymmetric radial modulation creates authentic fracture bevels instead of uniform ellipses.
                val radJitter = when (spec.tier) {
                    Tier.HERO -> 0.76 + rnd() * 0.42
                    Tier.MID -> 0.68 + rnd() * 0.54
                    Tier.SLIVER -> 0.65 + rnd() * 0.60
                }
                val lx = cos(a) * spec.rx * radJitter
                val ly = sin(a) * spec.ry * radJitter
                val rx = lx * cosR - ly * sinR
                val ry = lx * sinR + ly * cosR
                raw += Point(rx, ry)
            }

            // Re-center around polygon centroid so (0, 0) stays strictly inside the convex fan.
            val cx = raw.sumOf { it.x } / n
            val cy = raw.sumOf { it.y } / n
            val centered = raw.map { Point(it.x - cx, it.y - cy) }

            // Enforce strict CCW order in y-up space by sorting polar angle around centroid.
            val ordered = centered.sortedBy { atan2(it.y, it.x) }

            // Ensure convexity (remove any reflex corner if extreme jitter caused one, keeping >= 3 vertices).
            val convex = ArrayList<Point>(ordered.size)
            for (p in ordered) {
                while (convex.size >= 2) {
                    val a = convex[convex.size - 2]
                    val b = convex[convex.size - 1]
                    val cross = (b.x - a.x) * (p.y - b.y) - (b.y - a.y) * (p.x - b.x)
                    if (cross <= 1e-3 && convex.size + (ordered.size - ordered.indexOf(p)) > 3) {
                        convex.removeAt(convex.size - 1)
                    } else break
                }
                convex += p
            }

            // Convert to normalized viewport offsets (x / 500, y / 1050).
            return convex.map { Point(it.x / 500.0, it.y / 1050.0) }
        }

        val faces = ArrayList<Face>(specs.size)
        for (spec in specs) {
            val local = buildPolygon(spec)
            val phaseX = 2.0 * PI * rnd()
            val phaseY = 2.0 * PI * rnd()
            val depth = spec.depth
            val extent = local.maxOf { maxOf(abs(it.x) * .48, abs(it.y)) }.coerceAtLeast(0.06)
            val zoomBase = when (spec.tier) {
                Tier.HERO -> 0.41 + 0.08 * rnd()
                Tier.MID -> 0.37 + 0.10 * rnd()
                Tier.SLIVER -> 0.32 + 0.12 * rnd()
            }
            val zoom = zoomBase / extent
            val amp = when (spec.tier) {
                Tier.HERO -> 0.018 + 0.012 * rnd()
                Tier.MID -> 0.024 + 0.016 * rnd()
                Tier.SLIVER -> 0.030 + 0.022 * rnd()
            }
            val sway = when (spec.tier) {
                Tier.HERO -> 0.042 + 0.022 * rnd()
                Tier.MID -> 0.062 + 0.034 * rnd()
                Tier.SLIVER -> 0.085 + 0.055 * rnd()
            }
            // Subtle UV slant inside the shard so artwork feels optically fractured yet readable.
            val uvSlant = Math.toRadians(
                spec.tiltDeg * when (spec.tier) {
                    Tier.HERO -> if (spec.slot == 0) 0.18 else 0.32
                    Tier.MID -> 0.42
                    Tier.SLIVER -> 0.55
                }
            )
            val freqX = if (rnd() > .45) 2f else 1f
            val freqY = if (rnd() > .55) 2f else 1f
            val cxNdc = (spec.x / 500.0 - 1.0).toFloat()
            val cyNdc = (1.0 - spec.y / 1050.0).toFloat()
            val attributes = floatArrayOf(
                cxNdc, cyNdc, depth.toFloat(), spec.slot.toFloat(),
                phaseX.toFloat(), phaseY.toFloat(), amp.toFloat(), sway.toFloat(),
                ((rnd() - .5) * .16).toFloat(), ((rnd() - .5) * .14).toFloat(), zoom.toFloat(), uvSlant.toFloat(),
                freqX, freqY,
            )
            faces += Face(depth, local, attributes)
        }

        // Fan triangles carry distance 1 at the centre, 0 at the silhouette.
        // The fragment shader differentiates this value to obtain a pixel-width bevel.
        val vertexCount = faces.sumOf { it.corners.size * 3 }
        val buffer = ByteBuffer.allocateDirect(vertexCount * STRIDE * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()
        for (face in faces.sortedBy { it.depth }) {
            val points = face.corners
            for (i in points.indices) {
                val p = points[i]
                val q = points[(i + 1) % points.size]
                val normal = atan2(p.x - q.x, q.y - p.y).toFloat()
                buffer.put(0f).put(0f).put(1f).put(normal).put(face.attributes)
                buffer.put(p.x.toFloat()).put(p.y.toFloat()).put(0f).put(normal).put(face.attributes)
                buffer.put(q.x.toFloat()).put(q.y.toFloat()).put(0f).put(normal).put(face.attributes)
            }
        }
        buffer.flip()
        return buffer
    }
}
