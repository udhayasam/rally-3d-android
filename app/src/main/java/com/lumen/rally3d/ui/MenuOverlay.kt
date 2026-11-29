package com.lumen.rally3d.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.lumen.rally3d.data.CarCatalog
import com.lumen.rally3d.data.CarSpec
import com.lumen.rally3d.data.ProgressStore
import com.lumen.rally3d.data.TrackCatalog
import com.lumen.rally3d.data.TrackSpec
import com.lumen.rally3d.game.CarState
import com.lumen.rally3d.game.GameMode

object RetroUi {
    fun makeButton(context: Context, text: String, primary: Boolean = false, onClick: () -> Unit): Button {
        return Button(context).apply {
            this.text = text
            isAllCaps = true
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(24, 14, 24, 14)
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                if (primary) intArrayOf(0xFFFF7A18.toInt(), 0xFFCC4400.toInt())
                else intArrayOf(0xFF1B3A6B.toInt(), 0xFF0E2140.toInt())
            ).apply {
                cornerRadius = 10f
                setStroke(2, if (primary) 0xFFFFB24D.toInt() else 0xFF4D88D6.toInt())
            }
            setOnClickListener { onClick() }
        }
    }

    fun makePanel(context: Context): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 20, 24, 20)
            background = GradientDrawable().apply {
                setColor(0xD80A172E.toInt())
                cornerRadius = 16f
                setStroke(3, 0xFF4C86D4.toInt())
            }
        }
    }

    fun makeTitle(context: Context, text: String, sizeSp: Float = 26f, color: Int = 0xFFFF8C1A.toInt()): TextView {
        return TextView(context).apply {
            this.text = text
            setTextColor(color)
            textSize = sizeSp
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }

    fun makeBody(context: Context, text: String, sizeSp: Float = 13f, color: Int = 0xFFD9E6F7.toInt()): TextView {
        return TextView(context).apply {
            this.text = text
            setTextColor(color)
            textSize = sizeSp
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
    }

    fun makeStatBar(context: Context, label: String, value: Int): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 4, 0, 4)
            addView(makeBody(context, label.padEnd(9, ' '), 12f).apply {
                layoutParams = LinearLayout.LayoutParams(170, LinearLayout.LayoutParams.WRAP_CONTENT)
            })
            val bar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = value
                layoutParams = LinearLayout.LayoutParams(0, 18, 1f)
            }
            addView(bar)
        }
    }
}

class MenuOverlay(
    private val context: Context,
    private val store: ProgressStore,
    private val onShowroomCarChanged: (CarSpec) -> Unit,
    private val onStartRace: (GameMode, TrackSpec, CarSpec) -> Unit,
    private val onSettingsChanged: () -> Unit
) : FrameLayout(context) {

    private var currentMode: GameMode = GameMode.CHAMPIONSHIP
    private var selectedTrackIndex: Int = store.championshipTrackIndex
    private var selectedCarIndex: Int = CarCatalog.cars.indexOfFirst { it.id == store.selectedCarId }.coerceAtLeast(0)

    init {
        showMainMenu()
    }

    fun showMainMenu() {
        removeAllViews()
        visibility = View.VISIBLE
        onShowroomCarChanged(CarCatalog.cars[selectedCarIndex])

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(36, 28, 36, 28)
            gravity = Gravity.CENTER_VERTICAL
        }

        val leftPanel = RetroUi.makePanel(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.48f)
        }

        leftPanel.addView(RetroUi.makeTitle(context, "RALLY 3D", 34f, 0xFFFF8A14.toInt()))
        leftPanel.addView(RetroUi.makeBody(context, "CLASSIC MOBILE EDITION  •  CHAMP PTS: ${store.championshipPoints}", 12f, 0xFF9AC0F0.toInt()).apply {
            setPadding(0, 0, 0, 14)
        })

        val addMenuBtn = { label: String, primary: Boolean, action: () -> Unit ->
            val btn = RetroUi.makeButton(context, label, primary, action)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 10
            }
            leftPanel.addView(btn, lp)
        }

        addMenuBtn("Championship", true) {
            currentMode = GameMode.CHAMPIONSHIP
            selectedTrackIndex = store.championshipTrackIndex
            showStageAndCarSelect()
        }
        addMenuBtn("Time Trial", false) {
            currentMode = GameMode.TIME_TRIAL
            showStageAndCarSelect()
        }
        addMenuBtn("Quick Race", false) {
            currentMode = GameMode.QUICK_RACE
            showStageAndCarSelect()
        }
        addMenuBtn("Garage", false) { showGarage() }
        addMenuBtn("Options", false) { showOptions() }
        addMenuBtn("Help & About", false) { showAbout() }

        val rightSpacer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM or Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.52f)
        }
        val activeCar = CarCatalog.cars[selectedCarIndex]
        val badge = RetroUi.makePanel(context).apply {
            addView(RetroUi.makeTitle(context, activeCar.displayName.uppercase(), 18f, 0xFFFFFFFF.toInt()))
            addView(RetroUi.makeBody(context, "${activeCar.tierLabel} • TOP ${activeCar.displayTopKmh} KM/H", 12f, 0xFFFFAE42.toInt()))
        }
        rightSpacer.addView(badge, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        root.addView(leftPanel)
        root.addView(rightSpacer)
        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun showStageAndCarSelect() {
        removeAllViews()
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(28, 22, 28, 22)
        }

        // Left: Track list
        val trackPanel = RetroUi.makePanel(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.50f).apply {
                rightMargin = 16
            }
        }
        val modeName = when (currentMode) {
            GameMode.CHAMPIONSHIP -> "CHAMPIONSHIP STAGE"
            GameMode.TIME_TRIAL -> "TIME TRIAL - TRACK"
            GameMode.QUICK_RACE -> "QUICK RACE - TRACK"
        }
        trackPanel.addView(RetroUi.makeTitle(context, modeName, 18f))

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = 10
                bottomMargin = 10
            }
        }
        val listBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        TrackCatalog.tracks.forEachIndexed { idx, track ->
            val unlocked = store.isTrackUnlocked(track)
            val isSelected = idx == selectedTrackIndex
            val bestLap = store.getBestLapMs(track.id)
            val bestStr = if (bestLap > 0L) " • BEST ${HudOverlayView.formatTime(bestLap)}" else ""
            val lockText = if (unlocked) "" else " [LOCKED ${track.unlockPoints} PTS]"
            val label = "${idx + 1}. ${track.name}$lockText$bestStr"

            val btn = RetroUi.makeButton(context, label, isSelected) {
                if (unlocked) {
                    selectedTrackIndex = idx
                    showStageAndCarSelect()
                }
            }.apply {
                alpha = if (unlocked) 1f else 0.45f
                textSize = 12f
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
            }
            listBox.addView(btn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 8
            })
        }
        scroll.addView(listBox)
        trackPanel.addView(scroll)
        trackPanel.addView(RetroUi.makeButton(context, "Back", false) { showMainMenu() })

        // Right: Selected track info + Car switcher + Start button
        val rightPanel = RetroUi.makePanel(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.50f)
            gravity = Gravity.BOTTOM
        }
        val track = TrackCatalog.tracks[selectedTrackIndex]
        val car = CarCatalog.cars[selectedCarIndex]
        val carUnlocked = store.isCarUnlocked(car)
        onShowroomCarChanged(car)

        rightPanel.addView(RetroUi.makeTitle(context, track.name.uppercase(), 18f, Color.WHITE))
        rightPanel.addView(RetroUi.makeBody(context, track.subtitle, 12f, 0xFFB9D2F2.toInt()).apply {
            setPadding(0, 2, 0, 12)
        })

        rightPanel.addView(RetroUi.makeTitle(context, "CAR: ${car.displayName.uppercase()}" + if (!carUnlocked) " (LOCKED)" else "", 16f, 0xFFFF9A2E.toInt()))
        rightPanel.addView(RetroUi.makeStatBar(context, "SPEED", car.speedStat))
        rightPanel.addView(RetroUi.makeStatBar(context, "ACCEL", car.accelStat))
        rightPanel.addView(RetroUi.makeStatBar(context, "HANDLING", car.handlingStat))

        val carSwitcher = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 10, 0, 10)
        }
        val prevBtn = RetroUi.makeButton(context, "< PREV CAR", false) {
            selectedCarIndex = (selectedCarIndex - 1 + CarCatalog.cars.size) % CarCatalog.cars.size
            showStageAndCarSelect()
        }
        val nextBtn = RetroUi.makeButton(context, "NEXT CAR >", false) {
            selectedCarIndex = (selectedCarIndex + 1) % CarCatalog.cars.size
            showStageAndCarSelect()
        }
        carSwitcher.addView(prevBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = 8 })
        carSwitcher.addView(nextBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        rightPanel.addView(carSwitcher)

        val canStart = store.isTrackUnlocked(track) && carUnlocked
        val startBtn = RetroUi.makeButton(context, if (canStart) "START RACE!" else "UNLOCK AT ${car.unlockPoints} PTS", canStart) {
            if (canStart) {
                store.selectedCarId = car.id
                if (currentMode == GameMode.CHAMPIONSHIP) {
                    store.championshipTrackIndex = track.index
                }
                visibility = View.GONE
                onStartRace(currentMode, track, car)
            }
        }.apply {
            alpha = if (canStart) 1f else 0.5f
        }
        rightPanel.addView(startBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        root.addView(trackPanel)
        val rightCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.50f)
        }
        rightCol.addView(rightPanel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(rightCol)
        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun showGarage() {
        removeAllViews()
        val car = CarCatalog.cars[selectedCarIndex]
        val unlocked = store.isCarUnlocked(car)
        onShowroomCarChanged(car)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(32, 28, 32, 28)
            gravity = Gravity.CENTER_VERTICAL
        }

        val panel = RetroUi.makePanel(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.48f)
        }
        panel.addView(RetroUi.makeTitle(context, "GARAGE", 24f))
        panel.addView(RetroUi.makeTitle(context, car.displayName.uppercase(), 20f, Color.WHITE).apply { setPadding(0, 8, 0, 2) })
        val status = if (unlocked) "UNLOCKED • ${car.tierLabel}" else "LOCKED • NEED ${car.unlockPoints} CHAMP PTS"
        panel.addView(RetroUi.makeBody(context, status, 12f, if (unlocked) 0xFF70EE90.toInt() else 0xFFFF7070.toInt()).apply { setPadding(0, 0, 0, 12) })

        panel.addView(RetroUi.makeStatBar(context, "TOP SPD", car.speedStat))
        panel.addView(RetroUi.makeStatBar(context, "ACCEL", car.accelStat))
        panel.addView(RetroUi.makeStatBar(context, "GRIP", car.handlingStat))

        val navRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 14, 0, 10)
        }
        navRow.addView(
            RetroUi.makeButton(context, "< PREV", false) {
                selectedCarIndex = (selectedCarIndex - 1 + CarCatalog.cars.size) % CarCatalog.cars.size
                showGarage()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = 8 }
        )
        navRow.addView(
            RetroUi.makeButton(context, "NEXT >", false) {
                selectedCarIndex = (selectedCarIndex + 1) % CarCatalog.cars.size
                showGarage()
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        panel.addView(navRow)

        if (unlocked) {
            panel.addView(
                RetroUi.makeButton(context, "SELECT CAR", true) {
                    store.selectedCarId = car.id
                    showMainMenu()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 8 }
            )
        }
        panel.addView(RetroUi.makeButton(context, "BACK", false) { showMainMenu() })

        root.addView(panel)
        root.addView(View(context), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.52f))
        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun showOptions() {
        removeAllViews()
        val panelW = (resources.displayMetrics.widthPixels * 0.68f).toInt().coerceAtLeast(480)
        val scroll = ScrollView(context).apply {
            layoutParams = LayoutParams(panelW, LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        }
        val panel = RetroUi.makePanel(context)
        panel.addView(RetroUi.makeTitle(context, "OPTIONS", 24f).apply { setPadding(0, 0, 0, 12) })

        val addToggle = { label: String, onClick: () -> Unit ->
            panel.addView(
                RetroUi.makeButton(context, label, false, onClick),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10 }
            )
        }

        addToggle("SOUND EFFECTS: ${if (store.soundEnabled) "ON" else "OFF"}") {
            store.soundEnabled = !store.soundEnabled
            onSettingsChanged()
            showOptions()
        }
        addToggle("STEERING: ${if (store.tiltSteering) "TILT (GYRO)" else "ON-SCREEN BUTTONS"}") {
            store.tiltSteering = !store.tiltSteering
            onSettingsChanged()
            showOptions()
        }
        addToggle("SPEED UNIT: ${if (store.useMph) "MPH" else "KM/H"}") {
            store.useMph = !store.useMph
            onSettingsChanged()
            showOptions()
        }
        addToggle("UNLOCK ALL TRACKS & CARS: ${if (store.unlockAllFreePlay) "ON" else "OFF"}") {
            store.unlockAllFreePlay = !store.unlockAllFreePlay
            showOptions()
        }
        addToggle("RESET CHAMPIONSHIP PROGRESS") {
            store.resetProgress()
            selectedTrackIndex = 0
            selectedCarIndex = 0
            onSettingsChanged()
            showOptions()
        }

        panel.addView(RetroUi.makeButton(context, "BACK", true) { showMainMenu() })
        scroll.addView(panel)
        addView(scroll)
    }

    private fun showAbout() {
        removeAllViews()
        val panelW = (resources.displayMetrics.widthPixels * 0.72f).toInt().coerceAtLeast(480)
        val scroll = ScrollView(context).apply {
            layoutParams = LayoutParams(panelW, LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        }
        val panel = RetroUi.makePanel(context)
        panel.addView(RetroUi.makeTitle(context, "HELP & ABOUT", 22f).apply { setPadding(0, 0, 0, 10) })
        panel.addView(RetroUi.makeBody(context,
            "CONTROLS:\n" +
            "• Left/Right buttons (or Tilt in Options) to steer\n" +
            "• GAS & BRK pedals on bottom-right (tap brake in corners to drift!)\n" +
            "• CAM button toggles Chase Cam / Bumper Cam\n\n" +
            "CHAMPIONSHIP SCORING:\n" +
            "• 1st: 10 pts  |  2nd: 6 pts  |  3rd: 4 pts  |  4th: 2 pts\n" +
            "• Earn points to unlock all 12 stages & 4 rally cars.\n\n" +
            "Inspired by the classic 2005-2006 Nokia J2ME Rally 3D.",
            13f
        ).apply { setPadding(0, 0, 0, 16) })
        panel.addView(RetroUi.makeButton(context, "BACK", true) { showMainMenu() })
        scroll.addView(panel)
        addView(scroll)
    }

    fun showPauseMenu(
        onResume: () -> Unit,
        onRestart: () -> Unit,
        onToggleCam: () -> Unit,
        onQuit: () -> Unit
    ) {
        removeAllViews()
        visibility = View.VISIBLE
        val panelW = (resources.displayMetrics.widthPixels * 0.48f).toInt().coerceAtLeast(380)
        val panel = RetroUi.makePanel(context).apply {
            layoutParams = LayoutParams(panelW, LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        }
        panel.addView(RetroUi.makeTitle(context, "PAUSED", 24f).apply {
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 14)
        })
        val addBtn = { label: String, primary: Boolean, fn: () -> Unit ->
            panel.addView(
                RetroUi.makeButton(context, label, primary, fn),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10 }
            )
        }
        addBtn("RESUME", true) { visibility = View.GONE; onResume() }
        addBtn("RESTART STAGE", false) { visibility = View.GONE; onRestart() }
        addBtn("CAMERA: ${if (store.bumperCam) "BUMPER" else "CHASE"}", false) {
            onToggleCam()
            showPauseMenu(onResume, onRestart, onToggleCam, onQuit)
        }
        addBtn("QUIT TO MENU", false) { onQuit() }
        addView(panel)
    }

    fun showFinishOverlay(
        mode: GameMode,
        track: TrackSpec,
        standings: List<CarState>,
        playerPosition: Int,
        pointsEarned: Int,
        newBestLap: Boolean,
        unlockBanner: String?,
        onNextStage: (() -> Unit)?,
        onRaceAgain: () -> Unit,
        onMenu: () -> Unit
    ) {
        removeAllViews()
        visibility = View.VISIBLE
        val panelW = (resources.displayMetrics.widthPixels * 0.68f).toInt().coerceAtLeast(480)
        val panel = RetroUi.makePanel(context).apply {
            layoutParams = LayoutParams(panelW, LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        }
        val headline = when {
            mode == GameMode.TIME_TRIAL -> "TIME TRIAL COMPLETE"
            playerPosition == 1 -> "1ST PLACE — VICTORY!"
            else -> "${playerPosition}${ordinalSuffix(playerPosition)} PLACE FINISH"
        }
        panel.addView(RetroUi.makeTitle(context, headline, 22f))
        panel.addView(RetroUi.makeBody(context, track.name.uppercase(), 13f, 0xFF9AC0F0.toInt()).apply {
            setPadding(0, 0, 0, 10)
        })

        standings.forEachIndexed { idx, car ->
            val timeStr = if (car.finished) HudOverlayView.formatTime(car.finishTimeMs) else "RACING"
            val line = "${idx + 1}. ${car.name.padEnd(13, ' ')}  $timeStr"
            val color = if (car.isPlayer) 0xFFFFD038.toInt() else Color.WHITE
            panel.addView(RetroUi.makeBody(context, line, 14f, color))
        }

        if (pointsEarned > 0) {
            panel.addView(RetroUi.makeBody(context, "\n+$pointsEarned CHAMPIONSHIP PTS (TOTAL: ${store.championshipPoints})", 13f, 0xFF70EE90.toInt()))
        }
        if (newBestLap) {
            panel.addView(RetroUi.makeBody(context, "NEW TRACK BEST LAP RECORD!", 13f, 0xFFFFB020.toInt()))
        }
        if (!unlockBanner.isNullOrEmpty()) {
            panel.addView(RetroUi.makeBody(context, unlockBanner, 13f, 0xFF70EE90.toInt()))
        }

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 16, 0, 0)
        }
        if (onNextStage != null) {
            btnRow.addView(
                RetroUi.makeButton(context, "NEXT STAGE", true) { visibility = View.GONE; onNextStage() },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = 8 }
            )
        }
        btnRow.addView(
            RetroUi.makeButton(context, "RACE AGAIN", onNextStage == null) { visibility = View.GONE; onRaceAgain() },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = 8 }
        )
        btnRow.addView(
            RetroUi.makeButton(context, "MAIN MENU", false) { onMenu() },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        panel.addView(btnRow)
        addView(panel)
    }

    private fun ordinalSuffix(pos: Int): String = when (pos) {
        1 -> "ST"
        2 -> "ND"
        3 -> "RD"
        else -> "TH"
    }
}
