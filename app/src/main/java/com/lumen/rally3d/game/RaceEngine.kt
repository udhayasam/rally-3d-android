package com.lumen.rally3d.game

import com.lumen.rally3d.data.CarCatalog
import com.lumen.rally3d.data.CarSpec
import com.lumen.rally3d.data.TrackSpec
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class GameMode {
    CHAMPIONSHIP,
    TIME_TRIAL,
    QUICK_RACE
}

enum class RacePhase {
    SHOWROOM,
    COUNTDOWN,
    RACING,
    PAUSED,
    FINISHED
}

data class Particle(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var vz: Float = 0f,
    var life: Float = 0f,
    var maxLife: Float = 1f,
    var size: Float = 0.5f,
    var color: Int = 0xFFFFFFFF.toInt()
)

class AiDriver(
    val preferredLane: Float,
    val skill: Float
) {
    fun computeInput(car: CarState, player: CarState, spline: TrackSpline): CarInput {
        if (car.finished) {
            return CarInput(throttle = 0.25f, brake = 0f, steer = 0f)
        }
        val lookaheadDist = (14f + car.forwardSpeed * 0.42f).coerceIn(14f, 34f)
        val targetSample = spline.sampleAtDistance(car.lastS + lookaheadDist)
        val laneOffset = preferredLane * (spline.spec.roadHalfWidth * 0.48f)
        val tx = targetSample.x + targetSample.rx * laneOffset
        val tz = targetSample.z + targetSample.rz * laneOffset

        val desiredYaw = atan2(tx - car.x, -(tz - car.z))
        val yawErr = TrackSpline.normalizeAngle(desiredYaw - car.headingRad)
        val steer = (yawErr / 0.55f).coerceIn(-1f, 1f)

        // Subtle competitive pacing relative to player
        val gap = player.progressDistance - car.progressDistance
        val catchup = when {
            gap > 45f -> 1.07f
            gap < -45f -> 0.90f
            else -> 1.0f
        }
        val upcomingCurvature = abs(spline.sampleAtDistance(car.lastS + 20f).curvature)
        val cornerBrake = if (upcomingCurvature > 0.35f && car.forwardSpeed > 26f) 0.35f else 0f
        val throttle = (skill * catchup * (1f - cornerBrake * 0.4f)).coerceIn(0.65f, 1.0f)

        return CarInput(throttle = throttle, brake = cornerBrake, steer = steer)
    }
}

class RaceEngine {
    @Volatile
    var phase: RacePhase = RacePhase.SHOWROOM
        private set

    @Volatile
    var mode: GameMode = GameMode.QUICK_RACE
        private set

    lateinit var trackSpline: TrackSpline
        private set

    @Volatile
    var cars: List<CarState> = emptyList()
        private set
    private val aiDrivers: MutableList<AiDriver> = mutableListOf()

    val particles: Array<Particle> = Array(180) { Particle() }
    private var particleCursor = 0
    private val rng = Random(42)

    var countdownSeconds: Float = 3.5f
        private set
    var lastBeepSecond: Int = 4
        private set
    var raceElapsedMs: Long = 0L
        private set

    var playerPosition: Int = 1
        private set
    var newBestLap: Boolean = false
    var newBestRace: Boolean = false

    // Listener callbacks invoked on GL thread -> routed cleanly by Activity
    var onBeep: ((Int) -> Unit)? = null
    var onLapCompleted: ((Int) -> Unit)? = null
    var onCollision: (() -> Unit)? = null
    var onRaceFinished: (() -> Unit)? = null

    fun setupShowroom(carSpec: CarSpec, trackSpec: TrackSpec) {
        phase = RacePhase.SHOWROOM
        trackSpline = TrackSpline(trackSpec)
        aiDrivers.clear()
        val c = CarState(0, "Player", carSpec, true)
        cars = listOf(c)
        clearParticles()
    }

    fun startRace(mode: GameMode, trackSpec: TrackSpec, playerCar: CarSpec) {
        this.mode = mode
        this.trackSpline = TrackSpline(trackSpec)
        this.aiDrivers.clear()
        clearParticles()

        val gridCars = if (mode == GameMode.TIME_TRIAL) {
            listOf(playerCar)
        } else {
            val rivals = CarCatalog.cars.filter { it.id != playerCar.id }.shuffled(Random(trackSpec.index + 7))
            listOf(playerCar, rivals[0], rivals[1], rivals[2])
        }

        val totalLen = trackSpline.totalLength
        val aiProfiles = listOf(
            AiDriver(-0.45f, 0.96f),
            AiDriver(0.45f, 0.91f),
            AiDriver(0.0f, 0.86f)
        )

        val spawned = ArrayList<CarState>(gridCars.size)
        gridCars.forEachIndexed { idx, spec ->
            val isPlayer = (idx == 0)
            val name = if (isPlayer) "YOU" else spec.displayName
            val state = CarState(idx, name, spec, isPlayer)

            // Place in staggered 2x2 grid behind start line (player starts P4 in pack like classic Rally 3D, or P1 in Time Trial)
            val gridSlot = if (mode == GameMode.TIME_TRIAL) 0 else (gridCars.size - 1 - idx)
            val backDist = 6f + gridSlot * 7.5f
            val s = totalLen - backDist
            val sample = trackSpline.sampleAtDistance(s)
            val lane = if (mode == GameMode.TIME_TRIAL) 0f else if (gridSlot % 2 == 0) -2.4f else 2.4f

            state.x = sample.x + sample.rx * lane
            state.y = sample.y
            state.z = sample.z + sample.rz * lane
            state.headingRad = atan2(sample.tx, -sample.tz)
            state.lastS = s
            state.progressDistance = -backDist
            state.currentLap = 1
            state.sampleHintIndex = 0

            spawned.add(state)
            if (!isPlayer) {
                aiDrivers.add(aiProfiles[(idx - 1).coerceIn(0, aiProfiles.lastIndex)])
            }
        }
        cars = spawned

        countdownSeconds = 3.4f
        lastBeepSecond = 4
        raceElapsedMs = 0L
        playerPosition = cars.size
        newBestLap = false
        newBestRace = false
        phase = RacePhase.COUNTDOWN
    }

    fun pause() {
        if (phase == RacePhase.RACING || phase == RacePhase.COUNTDOWN) {
            phase = RacePhase.PAUSED
        }
    }

    fun resume() {
        if (phase == RacePhase.PAUSED) {
            phase = if (countdownSeconds > 0f) RacePhase.COUNTDOWN else RacePhase.RACING
        }
    }

    fun playerCar(): CarState? = cars.firstOrNull { it.isPlayer }

    fun update(dtRaw: Float, playerInput: CarInput) {
        val dt = dtRaw.coerceIn(0.001f, 0.05f)
        if (phase == RacePhase.PAUSED || phase == RacePhase.SHOWROOM) return

        if (phase == RacePhase.COUNTDOWN) {
            countdownSeconds -= dt
            val sec = kotlin.math.ceil(countdownSeconds.toDouble()).toInt().coerceAtLeast(0)
            if (sec < lastBeepSecond) {
                lastBeepSecond = sec
                onBeep?.invoke(sec)
            }
            if (countdownSeconds <= 0f) {
                phase = RacePhase.RACING
                cars.forEach { it.currentLapStartMs = 0L }
            }
            updateParticles(dt)
            return
        }

        if (phase == RacePhase.RACING) {
            raceElapsedMs += (dt * 1000f).toLong()
        }

        val player = cars.firstOrNull { it.isPlayer } ?: return
        val prevLap = player.currentLap
        val totalLaps = trackSpline.spec.laps

        var aiIdx = 0
        for (car in cars) {
            val input = when {
                car.finished -> CarInput(throttle = 0.25f)
                car.isPlayer -> playerInput
                else -> {
                    val driver = aiDrivers[aiIdx++]
                    driver.computeInput(car, player, trackSpline)
                }
            }
            val collided = CarPhysics.step(car, input, trackSpline, dt, raceElapsedMs, totalLaps)
            if (collided && car.isPlayer) {
                onCollision?.invoke()
            }
            if ((car.isDrifting || car.isOffroad) && car.speedKmh > 25f && rng.nextFloat() < 0.65f) {
                emitTireDust(car)
            }
        }

        if (cars.size > 1) {
            CarPhysics.resolveCarCollisions(cars)
        }

        if (player.currentLap > prevLap && !player.finished) {
            onLapCompleted?.invoke(player.currentLap)
        }

        // Update standings
        val sorted = getStandings()
        playerPosition = sorted.indexOfFirst { it.isPlayer } + 1

        if (player.finished && phase == RacePhase.RACING) {
            phase = RacePhase.FINISHED
            onRaceFinished?.invoke()
        }

        emitWeatherParticles(player)
        updateParticles(dt)
    }

    fun getStandings(): List<CarState> {
        return cars.sortedWith { a, b ->
            when {
                a.finished && b.finished -> a.finishTimeMs.compareTo(b.finishTimeMs)
                a.finished -> -1
                b.finished -> 1
                else -> b.progressDistance.compareTo(a.progressDistance)
            }
        }
    }

    private fun emitTireDust(car: CarState) {
        val fx = sin(car.headingRad)
        val fz = -cos(car.headingRad)
        val rx = cos(car.headingRad)
        val rz = sin(car.headingRad)
        val side = if (rng.nextBoolean()) 0.7f else -0.7f
        val px = car.x - fx * 1.4f + rx * side
        val pz = car.z - fz * 1.4f + rz * side
        val theme = trackSpline.spec.theme
        val dustColor = when (theme) {
            com.lumen.rally3d.data.SurfaceTheme.SNOW_BLIZZARD,
            com.lumen.rally3d.data.SurfaceTheme.ALPINE_SNOW,
            com.lumen.rally3d.data.SurfaceTheme.FROST_MIST -> 0xFFEAF2FA.toInt()
            com.lumen.rally3d.data.SurfaceTheme.SAND_DESERT,
            com.lumen.rally3d.data.SurfaceTheme.RED_SAND_CLIFF -> 0xFFD9AE6C.toInt()
            else -> 0xFF9C7E58.toInt()
        }
        spawnParticle(
            x = px,
            y = car.y + 0.25f,
            z = pz,
            vx = (rng.nextFloat() - 0.5f) * 2.2f,
            vy = 1.2f + rng.nextFloat() * 1.4f,
            vz = (rng.nextFloat() - 0.5f) * 2.2f,
            life = 0.45f,
            size = 0.65f,
            color = dustColor
        )
    }

    private fun emitWeatherParticles(player: CarState) {
        val weather = trackSpline.spec.weather
        if (weather == com.lumen.rally3d.data.WeatherType.NONE) return
        val count = when (weather) {
            com.lumen.rally3d.data.WeatherType.BLIZZARD -> 5
            com.lumen.rally3d.data.WeatherType.LIGHT_SNOW -> 2
            com.lumen.rally3d.data.WeatherType.SAND_BLOW -> 3
            else -> 0
        }
        for (i in 0 until count) {
            val px = player.x + (rng.nextFloat() - 0.5f) * 36f
            val pz = player.z + (rng.nextFloat() - 0.5f) * 36f
            val py = player.y + (if (weather == com.lumen.rally3d.data.WeatherType.SAND_BLOW) 1.5f + rng.nextFloat() * 4f else 10f)
            val vx = if (weather == com.lumen.rally3d.data.WeatherType.SAND_BLOW) 12f else 2.5f
            val vy = if (weather == com.lumen.rally3d.data.WeatherType.SAND_BLOW) -0.4f else -5.5f
            val color = if (weather == com.lumen.rally3d.data.WeatherType.SAND_BLOW) 0xFFE3BA74.toInt() else 0xFFFFFFFF.toInt()
            spawnParticle(px, py, pz, vx, vy, (rng.nextFloat() - 0.5f) * 2f, 1.4f, 0.24f, color)
        }
    }

    private fun spawnParticle(
        x: Float,
        y: Float,
        z: Float,
        vx: Float,
        vy: Float,
        vz: Float,
        life: Float,
        size: Float,
        color: Int
    ) {
        val p = particles[particleCursor]
        particleCursor = (particleCursor + 1) % particles.size
        p.active = true
        p.x = x
        p.y = y
        p.z = z
        p.vx = vx
        p.vy = vy
        p.vz = vz
        p.life = life
        p.maxLife = life
        p.size = size
        p.color = color
    }

    private fun updateParticles(dt: Float) {
        for (p in particles) {
            if (!p.active) continue
            p.life -= dt
            if (p.life <= 0f) {
                p.active = false
                continue
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt
        }
    }

    private fun clearParticles() {
        for (p in particles) p.active = false
    }
}
