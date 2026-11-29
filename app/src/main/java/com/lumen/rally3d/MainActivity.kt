package com.lumen.rally3d

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.lumen.rally3d.audio.RetroAudio
import com.lumen.rally3d.data.CarCatalog
import com.lumen.rally3d.data.CarSpec
import com.lumen.rally3d.data.ProgressStore
import com.lumen.rally3d.data.TrackCatalog
import com.lumen.rally3d.data.TrackSpec
import com.lumen.rally3d.game.GameMode
import com.lumen.rally3d.game.RaceEngine
import com.lumen.rally3d.game.RacePhase
import com.lumen.rally3d.gfx.RallyRenderer
import com.lumen.rally3d.ui.HudOverlayView
import com.lumen.rally3d.ui.MenuOverlay

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var store: ProgressStore
    private lateinit var engine: RaceEngine
    private lateinit var renderer: RallyRenderer
    private lateinit var glView: GLSurfaceView
    private lateinit var hudView: HudOverlayView
    private lateinit var menuOverlay: MenuOverlay
    private lateinit var audio: RetroAudio

    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null

    private var activeTrack: TrackSpec = TrackCatalog.tracks.first()
    private var activeCar: CarSpec = CarCatalog.cars.first()
    private var activeMode: GameMode = GameMode.CHAMPIONSHIP

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUi()

        store = ProgressStore(this)
        engine = RaceEngine()
        audio = RetroAudio().apply { enabled = store.soundEnabled }

        activeCar = CarCatalog.byId(store.selectedCarId)
        activeTrack = TrackCatalog.tracks[store.championshipTrackIndex]
        engine.setupShowroom(activeCar, activeTrack)

        lateinit var hudRef: HudOverlayView
        renderer = RallyRenderer(
            engine = engine,
            inputProvider = { hudRef.currentInput() },
            useBumperCamProvider = { store.bumperCam },
            onFrameUpdate = { _ ->
                val p = engine.playerCar()
                audio.activeEngine = (engine.phase == RacePhase.RACING || engine.phase == RacePhase.COUNTDOWN)
                audio.rpmNorm = p?.rpmNormalized ?: 0.2f
                audio.drifting = p?.isDrifting ?: false
                hudRef.postInvalidateOnAnimation()
            }
        )

        hudView = HudOverlayView(
            context = this,
            engine = engine,
            useMphProvider = { store.useMph },
            tiltEnabledProvider = { store.tiltSteering },
            onPauseClicked = { pauseRace() },
            onCamClicked = {
                store.bumperCam = !store.bumperCam
            }
        )
        hudRef = hudView

        glView = GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }

        menuOverlay = MenuOverlay(
            context = this,
            store = store,
            onShowroomCarChanged = { car ->
                renderer.showroomCar = car
            },
            onStartRace = { mode, track, car ->
                startRace(mode, track, car)
            },
            onSettingsChanged = {
                audio.enabled = store.soundEnabled
            }
        )

        engine.onBeep = { sec -> audio.triggerCountdownBeep(sec) }
        engine.onLapCompleted = { _ -> audio.triggerLapChime() }
        engine.onCollision = { audio.triggerCollision() }
        engine.onRaceFinished = {
            runOnUiThread { handleRaceFinished() }
        }

        val container = FrameLayout(this).apply {
            addView(glView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            addView(hudView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            addView(menuOverlay, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        setContentView(container)

        sensorManager = getSystemService(SENSOR_SERVICE) as? SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }

    private fun startRace(mode: GameMode, track: TrackSpec, car: CarSpec) {
        activeMode = mode
        activeTrack = track
        activeCar = car
        hudView.clearTouches()
        glView.queueEvent {
            engine.startRace(mode, track, car)
            renderer.requestTrackVisuals(track)
        }
    }

    private fun pauseRace() {
        if (engine.phase != RacePhase.RACING && engine.phase != RacePhase.COUNTDOWN) return
        engine.pause()
        hudView.clearTouches()
        menuOverlay.showPauseMenu(
            onResume = { engine.resume() },
            onRestart = { startRace(activeMode, activeTrack, activeCar) },
            onToggleCam = { store.bumperCam = !store.bumperCam },
            onQuit = { returnToMenu() }
        )
    }

    private fun returnToMenu() {
        hudView.clearTouches()
        glView.queueEvent {
            engine.setupShowroom(activeCar, activeTrack)
            renderer.requestTrackVisuals(activeTrack)
        }
        menuOverlay.showMainMenu()
    }

    private fun handleRaceFinished() {
        val player = engine.playerCar() ?: return
        val prevPoints = store.championshipPoints
        val pointsEarned = if (activeMode == GameMode.CHAMPIONSHIP) {
            when (engine.playerPosition) {
                1 -> 10
                2 -> 6
                3 -> 4
                else -> 2
            }
        } else 0

        if (pointsEarned > 0) {
            store.championshipPoints = prevPoints + pointsEarned
        }
        val newPoints = store.championshipPoints

        val newBestLap = if (player.bestLapMs > 0L) store.recordLapTime(activeTrack.id, player.bestLapMs) else false
        store.recordRaceTime(activeTrack.id, player.finishTimeMs)
        if (activeMode != GameMode.TIME_TRIAL) {
            store.recordFinishPosition(activeTrack.id, engine.playerPosition)
        }

        val unlockedItems = mutableListOf<String>()
        CarCatalog.cars.forEach {
            if (it.unlockPoints in (prevPoints + 1)..newPoints) {
                unlockedItems.add("CAR UNLOCKED: ${it.displayName}")
            }
        }
        TrackCatalog.tracks.forEach {
            if (it.unlockPoints in (prevPoints + 1)..newPoints) {
                unlockedItems.add("STAGE UNLOCKED: ${it.name}")
            }
        }

        val nextIdx = activeTrack.index + 1
        val nextTrack = if (activeMode == GameMode.CHAMPIONSHIP && nextIdx < TrackCatalog.tracks.size && store.isTrackUnlocked(TrackCatalog.tracks[nextIdx])) {
            TrackCatalog.tracks[nextIdx]
        } else null

        if (nextTrack != null) {
            store.championshipTrackIndex = nextTrack.index
        }

        menuOverlay.showFinishOverlay(
            mode = activeMode,
            track = activeTrack,
            standings = engine.getStandings(),
            playerPosition = engine.playerPosition,
            pointsEarned = pointsEarned,
            newBestLap = newBestLap,
            unlockBanner = unlockedItems.joinToString("\n").ifEmpty { null },
            onNextStage = nextTrack?.let { nxt -> { startRace(GameMode.CHAMPIONSHIP, nxt, activeCar) } },
            onRaceAgain = { startRace(activeMode, activeTrack, activeCar) },
            onMenu = { returnToMenu() }
        )
    }

    override fun onResume() {
        super.onResume()
        hideSystemUi()
        glView.onResume()
        audio.start()
        accelerometer?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
        audio.stop()
        glView.onPause()
        if (engine.phase == RacePhase.RACING) {
            pauseRace()
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!store.tiltSteering) return
        // In landscape orientation, event.values[1] tilts left (-Y) / right (+Y)
        val raw = (event.values[1] / 4.2f).coerceIn(-1f, 1f)
        hudView.tiltSteer = if (kotlin.math.abs(raw) < 0.08f) 0f else raw
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> { hudView.keyLeft = true; return true }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> { hudView.keyRight = true; return true }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_SPACE -> { hudView.keyGas = true; return true }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> { hudView.keyBrake = true; return true }
            KeyEvent.KEYCODE_BACK -> {
                if (engine.phase == RacePhase.RACING || engine.phase == RacePhase.COUNTDOWN) {
                    pauseRace()
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> { hudView.keyLeft = false; return true }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> { hudView.keyRight = false; return true }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_SPACE -> { hudView.keyGas = false; return true }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> { hudView.keyBrake = false; return true }
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun hideSystemUi() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}
