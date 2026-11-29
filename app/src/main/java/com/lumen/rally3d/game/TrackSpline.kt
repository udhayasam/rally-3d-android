package com.lumen.rally3d.game

import com.lumen.rally3d.data.TrackPointDef
import com.lumen.rally3d.data.TrackSpec
import kotlin.math.atan2
import kotlin.math.sqrt

data class TrackSample(
    val x: Float,
    val y: Float,
    val z: Float,
    val tx: Float,
    val ty: Float,
    val tz: Float,
    val rx: Float,
    val rz: Float,
    val curvature: Float,
    val dist: Float
)

data class TrackProjection(
    val sampleIndex: Int,
    val s: Float,
    val groundY: Float,
    val lateralOffset: Float,
    val trackYaw: Float,
    val slopeSin: Float
)

class TrackSpline(val spec: TrackSpec) {
    val samples: List<TrackSample>
    val totalLength: Float

    init {
        val raw = buildCatmullRomSamples(spec.controlPoints, SAMPLES_PER_SEGMENT)
        val count = raw.size
        val finalized = ArrayList<TrackSample>(count)
        var cumDist = 0f

        for (i in 0 until count) {
            val prev = raw[(i - 1 + count) % count]
            val curr = raw[i]
            val next = raw[(i + 1) % count]

            if (i > 0) {
                val dx = curr.x - prev.x
                val dy = curr.y - prev.y
                val dz = curr.z - prev.z
                cumDist += sqrt(dx * dx + dy * dy + dz * dz)
            }

            val vx = next.x - prev.x
            val vy = next.y - prev.y
            val vz = next.z - prev.z
            val len = sqrt(vx * vx + vy * vy + vz * vz).coerceAtLeast(0.0001f)
            val tx = vx / len
            val ty = vy / len
            val tz = vz / len

            val hLen = sqrt(tx * tx + tz * tz).coerceAtLeast(0.0001f)
            val htx = tx / hLen
            val htz = tz / hLen
            // Right vector on XZ plane: forward x up
            val rx = -htz
            val rz = htx

            // Curvature estimate (signed yaw delta)
            val prev2 = raw[(i - 3 + count) % count]
            val next2 = raw[(i + 3) % count]
            val a1 = atan2(curr.x - prev2.x, -(curr.z - prev2.z))
            val a2 = atan2(next2.x - curr.x, -(next2.z - curr.z))
            val curvature = normalizeAngle(a2 - a1)

            finalized.add(
                TrackSample(
                    x = curr.x,
                    y = curr.y,
                    z = curr.z,
                    tx = tx,
                    ty = ty,
                    tz = tz,
                    rx = rx,
                    rz = rz,
                    curvature = curvature,
                    dist = cumDist
                )
            )
        }

        val last = raw.last()
        val first = raw.first()
        val closeDx = first.x - last.x
        val closeDy = first.y - last.y
        val closeDz = first.z - last.z
        totalLength = cumDist + sqrt(closeDx * closeDx + closeDy * closeDy + closeDz * closeDz)
        samples = finalized
    }

    fun sampleAtDistance(dist: Float): TrackSample {
        var d = dist % totalLength
        if (d < 0f) d += totalLength
        // Binary search on samples.dist
        var lo = 0
        var hi = samples.lastIndex
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (samples[mid].dist <= d) lo = mid else hi = mid - 1
        }
        return samples[lo]
    }

    fun project(x: Float, z: Float, hintIndex: Int = -1): TrackProjection {
        val n = samples.size
        var bestIdx = 0
        var bestDistSq = Float.MAX_VALUE

        if (hintIndex in 0 until n) {
            for (offset in -45..45) {
                val idx = (hintIndex + offset + n) % n
                val s = samples[idx]
                val dx = x - s.x
                val dz = z - s.z
                val dSq = dx * dx + dz * dz
                if (dSq < bestDistSq) {
                    bestDistSq = dSq
                    bestIdx = idx
                }
            }
        }

        // Fallback to full scan if far from hint
        if (hintIndex !in 0 until n || bestDistSq > 900f) {
            bestDistSq = Float.MAX_VALUE
            for (i in 0 until n) {
                val s = samples[i]
                val dx = x - s.x
                val dz = z - s.z
                val dSq = dx * dx + dz * dz
                if (dSq < bestDistSq) {
                    bestDistSq = dSq
                    bestIdx = i
                }
            }
        }

        val s0 = samples[bestIdx]
        val nextIdx = (bestIdx + 1) % n
        val s1 = samples[nextIdx]

        val segX = s1.x - s0.x
        val segZ = s1.z - s0.z
        val segLenSq = (segX * segX + segZ * segZ).coerceAtLeast(0.0001f)
        val t = (((x - s0.x) * segX + (z - s0.z) * segZ) / segLenSq).coerceIn(0f, 1f)

        val px = s0.x + segX * t
        val py = s0.y + (s1.y - s0.y) * t
        val pz = s0.z + segZ * t

        val segFullDist = if (nextIdx == 0) totalLength - s0.dist else s1.dist - s0.dist
        val sDist = s0.dist + segFullDist * t

        val tx = s0.tx + (s1.tx - s0.tx) * t
        val ty = s0.ty + (s1.ty - s0.ty) * t
        val tz = s0.tz + (s1.tz - s0.tz) * t

        val rx = s0.rx + (s1.rx - s0.rx) * t
        val rz = s0.rz + (s1.rz - s0.rz) * t
        val lateral = (x - px) * rx + (z - pz) * rz
        val trackYaw = atan2(tx, -tz)

        return TrackProjection(
            sampleIndex = bestIdx,
            s = sDist,
            groundY = py,
            lateralOffset = lateral,
            trackYaw = trackYaw,
            slopeSin = ty
        )
    }

    private fun buildCatmullRomSamples(
        pts: List<TrackPointDef>,
        subdivisions: Int
    ): List<TrackPointDef> {
        val count = pts.size
        val out = ArrayList<TrackPointDef>(count * subdivisions)
        for (i in 0 until count) {
            val p0 = pts[(i - 1 + count) % count]
            val p1 = pts[i]
            val p2 = pts[(i + 1) % count]
            val p3 = pts[(i + 2) % count]
            for (step in 0 until subdivisions) {
                val t = step.toFloat() / subdivisions
                out.add(catmullRom(p0, p1, p2, p3, t))
            }
        }
        return out
    }

    private fun catmullRom(
        p0: TrackPointDef,
        p1: TrackPointDef,
        p2: TrackPointDef,
        p3: TrackPointDef,
        t: Float
    ): TrackPointDef {
        val t2 = t * t
        val t3 = t2 * t
        val x = 0.5f * ((2f * p1.x) + (-p0.x + p2.x) * t +
            (2f * p0.x - 5f * p1.x + 4f * p2.x - p3.x) * t2 +
            (-p0.x + 3f * p1.x - 3f * p2.x + p3.x) * t3)
        val y = 0.5f * ((2f * p1.y) + (-p0.y + p2.y) * t +
            (2f * p0.y - 5f * p1.y + 4f * p2.y - p3.y) * t2 +
            (-p0.y + 3f * p1.y - 3f * p2.y + p3.y) * t3)
        val z = 0.5f * ((2f * p1.z) + (-p0.z + p2.z) * t +
            (2f * p0.z - 5f * p1.z + 4f * p2.z - p3.z) * t2 +
            (-p0.z + 3f * p1.z - 3f * p2.z + p3.z) * t3)
        return TrackPointDef(x, y, z)
    }

    companion object {
        private const val SAMPLES_PER_SEGMENT = 36

        fun normalizeAngle(a: Float): Float {
            var r = a
            while (r > Math.PI.toFloat()) r -= (2.0 * Math.PI).toFloat()
            while (r < -Math.PI.toFloat()) r += (2.0 * Math.PI).toFloat()
            return r
        }
    }
}
