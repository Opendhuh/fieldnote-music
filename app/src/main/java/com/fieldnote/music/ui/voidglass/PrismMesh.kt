package com.fieldnote.music.ui.voidglass

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2

/** The same seeded paper cutting plan as the preview. No vertex updates while playing. */
internal object PrismMesh {
    const val PERIOD_MS = 48_000.0
    const val STRIDE = 18
    const val MAX_COVERS = 12

    fun phase(ms: Double): Float {
        val wrapped = ms % PERIOD_MS
        return ((if (wrapped < 0) wrapped + PERIOD_MS else wrapped) / PERIOD_MS).toFloat()
    }

    private data class Point(val x: Double, val y: Double) {
        fun squaredDistance(to: Point): Double {
            val dx = to.x - x
            val dy = to.y - y
            return dx * dx + dy * dy
        }
    }

    private class Face(
        val depth: Double,
        val corners: List<Point>,
        val attributes: FloatArray,
    )

    fun vertices(): FloatBuffer {
        // Coordinates are in a 1000 x 2100 reference viewport with a 1380-unit repeat.
        val rows = listOf(
            intArrayOf(-280, -170, 55, -210, 596, -115, 941, -190),
            intArrayOf(-115, 218, 242, 449, 505, 291, 808, 502),
            intArrayOf(-256, 786, 106, 711, 646, 912, 942, 662),
            intArrayOf(-76, 1110, 311, 1290, 499, 1058, 845, 1327),
            intArrayOf(-281, 1810, 35, 1603, 601, 1734, 983, 1510),
            intArrayOf(-85, 2310, 211, 2270, 469, 2390, 880, 2260),
        ).map { row ->
            List(5) { i ->
                val j = (i % 4) * 2
                Point(row[j].toDouble() + if (i == 4) 1380.0 else 0.0, row[j + 1].toDouble())
            }
        }
        // The higher four slots wrap back to 0–3 with the original eight covers.
        val slots = intArrayOf(0, 6, 3, 1, 5, 0, 4, 6, 7, 9, 5, 10, 11, 4, 8, 7, 6, 3, 1, 4)
        val split = setOf(1, 4, 7, 10, 12, 15, 17)
        val faces = ArrayList<Face>(27)
        var seed = 541L
        fun rnd(): Double {
            seed = (1_664_525L * seed + 1_013_904_223L) and 0xffff_ffffL
            return seed / 4_294_967_296.0
        }
        fun add(slot: Int, vararg polygon: Point) {
            val x = polygon.sumOf { it.x } / polygon.size
            val y = polygon.sumOf { it.y } / polygon.size
            val shrink = .72 + rnd() * .09
            val local = polygon.map { Point((it.x - x) * shrink / 500, (y - it.y) * shrink / 1050) }
            val phaseX = 2 * PI * rnd()
            val phaseY = 2 * PI * rnd()
            val depth = .46 + .52 * rnd()
            val extent = local.maxOf { maxOf(abs(it.x) * .48, abs(it.y)) }
            val zoom = (.396 + .095 * rnd()) / extent
            val amp = .022 + .014 * rnd()
            val tilt = .048 + .026 * rnd()
            val freqX = if (rnd() > .5) 2f else 1f
            val freqY = if (rnd() > .5) 2f else 1f
            val attributes = floatArrayOf(
                (x / 500 - 1).toFloat(), (1 - y / 1050).toFloat(), depth.toFloat(), slot.toFloat(),
                phaseX.toFloat(), phaseY.toFloat(), amp.toFloat(), tilt.toFloat(),
                ((rnd() - .5) * .13).toFloat(), ((rnd() - .5) * .11).toFloat(), zoom.toFloat(), 0f,
                freqX, freqY,
            )
            faces += Face(depth, local, attributes)
        }

        for (i in slots.indices) {
            val r = i / 4
            val k = i % 4
            val a = rows[r][k]
            val b = rows[r][k + 1]
            val c = rows[r + 1][k + 1]
            val d = rows[r + 1][k]
            val slot = slots[i]
            val other = (slot + 3) % 8
            when {
                i !in split -> add(slot, a, d, c, b)
                a.squaredDistance(c) < b.squaredDistance(d) -> {
                    add(slot, a, d, c)
                    add(other, a, c, b)
                }
                else -> {
                    add(slot, a, d, b)
                    add(other, d, c, b)
                }
            }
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
