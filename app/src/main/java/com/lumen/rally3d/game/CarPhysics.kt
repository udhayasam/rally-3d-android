package com.lumen.rally3d.game

import com.lumen.rally3d.data.CarSpec
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class CarInput(
    val throttle: Float = 0f, // 0..1
    val brake: Float = 0f,    // 0..1
    val steer: Float = 0f     // -1 (left) .. +1 (right)
)

class CarState(
    val index: Int,
    val name: String,
    val spec: CarSpec,
    val isPlayer: Boolean
) {
    var x: Float = 0f
    var y: Float = 0f
    var z: Float = 0f

    var vx: Float = 0f
    var vz: Float = 0f

    var headingRad: Float = 0f // 0 = -Z, +PI/2 = +X
    var visualPitchRad: Float = 0f
    var visualRollRad: Float = 0f
    var wheelSteerAngle: Float = 0f
    var wheelSpinAngle: Float = 0f

    var forwardSpeed: Float = 0f
    var lateralSpeed: Float = 0f
    var speedKmh: Float = 0f
    var rpmNormalized: Float = 0.15f
    var gear: Int = 1

    var isOffroad: Boolean = false
    var isDrifting: Boolean = false
    var isBraking: Boolean = false
    var wrongWay: Boolean = false
    var impactTimer: Float = 0f

    var sampleHintIndex: Int = -1
    var lastS: Float = 0f
    var progressDistance: Float = 0f
    var currentLap: Int = 1
    var currentLapStartMs: Long = 0L
    var lastLapMs: Long = 0L
    var bestLapMs: Long = 0L
    var finished: Boolean = false
    var finishTimeMs: Long = 0L
}

object CarPhysics {
    fun step(
        car: CarState,
        input: CarInput,
        spline: TrackSpline,
        dt: Float,
        raceElapsedMs: Long,
        totalLaps: Int
    ): Boolean {
        val spec = car.spec
        val track = spline.spec

        val proj = spline.project(car.x, car.z, car.sampleHintIndex)
        car.sampleHintIndex = proj.sampleIndex

        val halfRoad = track.roadHalfWidth
        val shoulderLimit = halfRoad + 3.8f
        car.isOffroad = abs(proj.lateralOffset) > halfRoad
        car.isBraking = input.brake > 0.1f

        val fx = sin(car.headingRad)
        val fz = -cos(car.headingRad)
        val rx = cos(car.headingRad)
        val rz = sin(car.headingRad)

        var fwdVel = car.vx * fx + car.vz * fz
        var latVel = car.vx * rx + car.vz * rz

        // Steering scales smoothly with speed (and reverses naturally when backing up)
        val speedNorm = (abs(fwdVel) / spec.topSpeedMps).coerceIn(0f, 1f)
        val steerFactor = (0.35f + 0.65f * (1f - 0.32f * speedNorm)) *
            (abs(fwdVel) / 4.0f).coerceIn(0f, 1f)
        val dirSign = if (fwdVel >= -0.5f) 1f else -1f
        car.headingRad = TrackSpline.normalizeAngle(
            car.headingRad + input.steer * spec.turnRate * steerFactor * dirSign * dt
        )

        // Recompute basis after heading turn
        val nfx = sin(car.headingRad)
        val nfz = -cos(car.headingRad)
        val nrx = cos(car.headingRad)
        val nrz = sin(car.headingRad)

        // Effective top speed & grip
        val surfaceFactor = if (car.isOffroad) spec.offroadRetention else 1.0f
        val grip = track.surfaceGrip * (if (car.isOffroad) 0.72f else 1.0f)
        val effectiveTop = spec.topSpeedMps * surfaceFactor

        // Slope gravity component
        val headingDotTrack = nfx * sin(proj.trackYaw) + nfz * (-cos(proj.trackYaw))
        val slopeForce = -proj.slopeSin * headingDotTrack * 11.5f

        // Throttle / brake / reverse
        if (input.throttle > 0.01f) {
            val accelScale = (1f - (fwdVel / effectiveTop).coerceIn(0f, 1.05f) * 0.72f).coerceAtLeast(0.15f)
            fwdVel += input.throttle * spec.acceleration * accelScale * grip * dt
        }
        if (input.brake > 0.01f) {
            if (fwdVel > 1.0f) {
                fwdVel -= input.brake * 32.0f * grip * dt
            } else {
                fwdVel -= input.brake * 14.0f * dt
                if (fwdVel < -14.0f) fwdVel = -14.0f
            }
        }

        // Rolling drag & aerodynamic drag
        val drag = if (car.isOffroad) 2.2f else 0.75f
        fwdVel += slopeForce * dt
        fwdVel -= fwdVel * drag * dt * 0.45f
        if (input.throttle < 0.05f && input.brake < 0.05f) {
            fwdVel -= fwdVel * 0.85f * dt
        }
        if (fwdVel > effectiveTop) {
            fwdVel -= (fwdVel - effectiveTop) * 3.5f * dt
        }

        // Lateral tire friction (creates authentic Rally 3D sliding/drifting!)
        val driftGrip = spec.driftGrip * grip * (if (input.brake > 0.1f && fwdVel > 10f) 0.65f else 1f)
        latVel -= latVel * (driftGrip * dt).coerceAtMost(0.95f)

        car.isDrifting = abs(latVel) > 3.6f && abs(fwdVel) > 12f
        car.vx = nfx * fwdVel + nrx * latVel
        car.vz = nfz * fwdVel + nrz * latVel

        car.x += car.vx * dt
        car.z += car.vz * dt

        // Re-project for wall/barrier clamp & elevation
        val postProj = spline.project(car.x, car.z, car.sampleHintIndex)
        car.sampleHintIndex = postProj.sampleIndex
        car.y = postProj.groundY

        var collided = false
        if (abs(postProj.lateralOffset) > shoulderLimit) {
            collided = true
            val sign = if (postProj.lateralOffset > 0f) 1f else -1f
            val push = abs(postProj.lateralOffset) - shoulderLimit
            val sSample = spline.samples[postProj.sampleIndex]
            car.x -= sSample.rx * sign * push
            car.z -= sSample.rz * sign * push

            // Bounce velocity inward & cut speed
            val vn = car.vx * sSample.rx + car.vz * sSample.rz
            if (vn * sign > 0f) {
                car.vx -= sSample.rx * vn * 1.35f
                car.vz -= sSample.rz * vn * 1.35f
            }
            car.vx *= 0.68f
            car.vz *= 0.68f
            car.impactTimer = 0.25f
        }

        if (car.impactTimer > 0f) {
            car.impactTimer = (car.impactTimer - dt).coerceAtLeast(0f)
        }

        // Visual attitude
        car.forwardSpeed = fwdVel
        car.lateralSpeed = latVel
        val totalSpeed = sqrt(car.vx * car.vx + car.vz * car.vz)
        car.speedKmh = (totalSpeed * 3.6f)
        car.wheelSteerAngle = car.wheelSteerAngle + (input.steer * 0.42f - car.wheelSteerAngle) * (10f * dt).coerceAtMost(1f)
        car.wheelSpinAngle = (car.wheelSpinAngle + fwdVel * dt * 2.8f) % (Math.PI.toFloat() * 2f)

        val targetPitch = -postProj.slopeSin * headingDotTrack * 0.9f
        val targetRoll = (latVel / 18f).coerceIn(-0.14f, 0.14f)
        car.visualPitchRad += (targetPitch - car.visualPitchRad) * (8f * dt).coerceAtMost(1f)
        car.visualRollRad += (targetRoll - car.visualRollRad) * (8f * dt).coerceAtMost(1f)

        // Gear & RPM simulation
        val speedRatio = (car.speedKmh / spec.displayTopKmh.toFloat()).coerceIn(0f, 1.05f)
        car.gear = when {
            fwdVel < -0.5f -> 0 // R
            speedRatio < 0.22f -> 1
            speedRatio < 0.42f -> 2
            speedRatio < 0.64f -> 3
            speedRatio < 0.84f -> 4
            else -> 5
        }
        val gearSlice = (speedRatio * 5f) % 1f
        car.rpmNormalized = (0.22f + gearSlice * 0.72f + (if (car.isDrifting) 0.1f else 0f)).coerceIn(0.18f, 1.0f)

        // Wrong way check
        val angleToTrack = abs(TrackSpline.normalizeAngle(car.headingRad - postProj.trackYaw))
        car.wrongWay = angleToTrack > 1.95f && fwdVel > 2.5f

        // Lap & progress distance update
        var deltaS = postProj.s - car.lastS
        if (deltaS < -spline.totalLength * 0.5f) deltaS += spline.totalLength
        if (deltaS > spline.totalLength * 0.5f) deltaS -= spline.totalLength
        car.lastS = postProj.s
        car.progressDistance += deltaS

        if (!car.finished) {
            val completedLaps = (car.progressDistance / spline.totalLength).toInt()
            val newLap = max(1, completedLaps + 1)
            if (newLap > car.currentLap && car.progressDistance >= car.currentLap * spline.totalLength) {
                val lapDuration = raceElapsedMs - car.currentLapStartMs
                if (lapDuration > 2500L) {
                    car.lastLapMs = lapDuration
                    if (car.bestLapMs == 0L || lapDuration < car.bestLapMs) {
                        car.bestLapMs = lapDuration
                    }
                }
                car.currentLapStartMs = raceElapsedMs
                car.currentLap = newLap
                if (completedLaps >= totalLaps) {
                    car.finished = true
                    car.finishTimeMs = raceElapsedMs
                }
            }
        }

        return collided
    }

    fun resolveCarCollisions(cars: List<CarState>) {
        val radius = 1.65f
        val minDist = radius * 2f
        val minDistSq = minDist * minDist
        for (i in 0 until cars.size) {
            for (j in i + 1 until cars.size) {
                val a = cars[i]
                val b = cars[j]
                val dx = b.x - a.x
                val dz = b.z - a.z
                val dSq = dx * dx + dz * dz
                if (dSq in 0.0001f..minDistSq) {
                    val d = sqrt(dSq)
                    val nx = dx / d
                    val nz = dz / d
                    val overlap = (minDist - d) * 0.5f
                    a.x -= nx * overlap
                    a.z -= nz * overlap
                    b.x += nx * overlap
                    b.z += nz * overlap

                    val rvx = b.vx - a.vx
                    val rvz = b.vz - a.vz
                    val sepVel = rvx * nx + rvz * nz
                    if (sepVel < 0f) {
                        val impulse = -sepVel * 0.75f
                        a.vx -= nx * impulse
                        a.vz -= nz * impulse
                        b.vx += nx * impulse
                        b.vz += nz * impulse
                    }
                }
            }
        }
    }
}
