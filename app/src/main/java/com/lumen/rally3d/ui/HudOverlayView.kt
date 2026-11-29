package com.lumen.rally3d.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import com.lumen.rally3d.game.CarInput
import com.lumen.rally3d.game.GameMode
import com.lumen.rally3d.game.RaceEngine
import com.lumen.rally3d.game.RacePhase
import kotlin.math.ceil

class HudOverlayView(
    context: Context,
    private val engine: RaceEngine,
    private val useMphProvider: () -> Boolean,
    private val tiltEnabledProvider: () -> Boolean,
    private val onPauseClicked: () -> Unit,
    private val onCamClicked: () -> Unit
) : View(context) {

    @Volatile
    var touchSteer: Float = 0f
        private set
    @Volatile
    var touchThrottle: Float = 0f
        private set
    @Volatile
    var touchBrake: Float = 0f
        private set

    @Volatile
    var tiltSteer: Float = 0f
    @Volatile
    var keyLeft = false
    @Volatile
    var keyRight = false
    @Volatile
    var keyGas = false
    @Volatile
    var keyBrake = false

    private val activePointers = HashMap<Int, String>()

    private val leftRect = RectF()
    private val rightRect = RectF()
    private val gasRect = RectF()
    private val brakeRect = RectF()
    private val pauseRect = RectF()
    private val camRect = RectF()
    private val minimapRect = RectF()

    private val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(175, 10, 22, 44)
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(220, 90, 148, 220)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val accentTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 165, 24)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val trackMapPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(210, 210, 224, 240)
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val btnFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rpmBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(200, 25, 32, 48)
        style = Paint.Style.FILL
    }

    private var cachedTrackId: String? = null
    private val minimapPath = Path()
    private var mapMinX = 0f
    private var mapMaxX = 1f
    private var mapMinZ = 0f
    private var mapMaxZ = 1f

    fun currentInput(): CarInput {
        val rawSteer = when {
            keyLeft && !keyRight -> -1f
            keyRight && !keyLeft -> 1f
            touchSteer != 0f -> touchSteer
            tiltEnabledProvider() -> tiltSteer
            else -> 0f
        }
        val throttle = if (keyGas || touchThrottle > 0.5f) 1f else 0f
        val brake = if (keyBrake || touchBrake > 0.5f) 1f else 0f
        return CarInput(throttle = throttle, brake = brake, steer = rawSteer.coerceIn(-1f, 1f))
    }

    fun clearTouches() {
        activePointers.clear()
        touchSteer = 0f
        touchThrottle = 0f
        touchBrake = 0f
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val pad = h * 0.035f
        val btnSize = h * 0.19f
        val topBtnH = h * 0.085f
        val topBtnW = h * 0.14f

        minimapRect.set(pad, pad, pad + h * 0.25f, pad + h * 0.25f)

        pauseRect.set(w - pad - topBtnW, pad, w - pad, pad + topBtnH)
        camRect.set(pauseRect.left - pad * 0.6f - topBtnW, pad, pauseRect.left - pad * 0.6f, pad + topBtnH)

        leftRect.set(pad, h - pad - btnSize, pad + btnSize, h - pad)
        rightRect.set(leftRect.right + pad * 0.7f, h - pad - btnSize, leftRect.right + pad * 0.7f + btnSize, h - pad)

        gasRect.set(w - pad - btnSize, h - pad - btnSize, w - pad, h - pad)
        brakeRect.set(gasRect.left - pad * 0.7f - btnSize * 0.9f, h - pad - btnSize * 0.88f, gasRect.left - pad * 0.7f, h - pad)

        cachedTrackId = null
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (engine.phase != RacePhase.RACING && engine.phase != RacePhase.COUNTDOWN) {
            return false
        }
        val action = event.actionMasked
        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                val id = event.getPointerId(idx)
                val x = event.getX(idx)
                val y = event.getY(idx)
                if (pauseRect.contains(x, y)) {
                    onPauseClicked()
                    return true
                }
                if (camRect.contains(x, y)) {
                    onCamClicked()
                    return true
                }
                val tag = hitTestControl(x, y)
                if (tag != null) activePointers[id] = tag
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val id = event.getPointerId(i)
                    val x = event.getX(i)
                    val y = event.getY(i)
                    val tag = hitTestControl(x, y)
                    if (tag != null) {
                        activePointers[id] = tag
                    } else {
                        activePointers.remove(id)
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val idx = event.actionIndex
                activePointers.remove(event.getPointerId(idx))
            }
            MotionEvent.ACTION_CANCEL -> {
                activePointers.clear()
            }
        }
        recomputeTouchState()
        return true
    }

    private fun hitTestControl(x: Float, y: Float): String? {
        if (!tiltEnabledProvider()) {
            if (expandRect(leftRect, 14f).contains(x, y)) return "LEFT"
            if (expandRect(rightRect, 14f).contains(x, y)) return "RIGHT"
        }
        if (expandRect(gasRect, 14f).contains(x, y)) return "GAS"
        if (expandRect(brakeRect, 14f).contains(x, y)) return "BRAKE"
        return null
    }

    private fun expandRect(r: RectF, m: Float): RectF =
        RectF(r.left - m, r.top - m, r.right + m, r.bottom + m)

    private fun recomputeTouchState() {
        val left = activePointers.values.contains("LEFT")
        val right = activePointers.values.contains("RIGHT")
        touchSteer = when {
            left && !right -> -1f
            right && !left -> 1f
            else -> 0f
        }
        touchThrottle = if (activePointers.values.contains("GAS")) 1f else 0f
        touchBrake = if (activePointers.values.contains("BRAKE")) 1f else 0f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (engine.phase == RacePhase.SHOWROOM) return

        val player = engine.playerCar() ?: return
        val h = height.toFloat()
        val w = width.toFloat()

        drawMinimap(canvas)
        drawTopTelemetry(canvas, player, w, h)
        drawTopButtons(canvas, h)
        drawSpeedometer(canvas, player, w, h)

        if (engine.phase == RacePhase.RACING || engine.phase == RacePhase.COUNTDOWN) {
            drawTouchButtons(canvas, h)
        }

        if (engine.phase == RacePhase.COUNTDOWN) {
            val sec = ceil(engine.countdownSeconds.toDouble()).toInt()
            val label = if (sec > 0) sec.toString() else "GO!"
            textPaint.textSize = h * 0.22f
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.color = Color.BLACK
            canvas.drawText(label, w / 2f + 4f, h * 0.48f + 4f, textPaint)
            textPaint.color = if (sec > 0) Color.rgb(255, 196, 20) else Color.rgb(70, 240, 90)
            canvas.drawText(label, w / 2f, h * 0.48f, textPaint)
        } else if (player.wrongWay && engine.phase == RacePhase.RACING) {
            textPaint.textSize = h * 0.08f
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.color = Color.rgb(255, 65, 50)
            canvas.drawText("WRONG WAY!", w / 2f, h * 0.34f, textPaint)
        }
    }

    private fun ensureMinimapCache() {
        val spline = engine.trackSpline
        if (cachedTrackId == spline.spec.id) return
        cachedTrackId = spline.spec.id

        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minZ = Float.MAX_VALUE
        var maxZ = -Float.MAX_VALUE
        for (s in spline.samples) {
            if (s.x < minX) minX = s.x
            if (s.x > maxX) maxX = s.x
            if (s.z < minZ) minZ = s.z
            if (s.z > maxZ) maxZ = s.z
        }
        mapMinX = minX
        mapMaxX = maxX
        mapMinZ = minZ
        mapMaxZ = maxZ

        minimapPath.reset()
        spline.samples.forEachIndexed { idx, s ->
            val mx = mapX(s.x)
            val my = mapY(s.z)
            if (idx == 0) minimapPath.moveTo(mx, my) else minimapPath.lineTo(mx, my)
        }
        minimapPath.close()
    }

    private fun mapX(wx: Float): Float {
        val pad = minimapRect.width() * 0.14f
        val span = (mapMaxX - mapMinX).coerceAtLeast(1f)
        val scale = (minimapRect.width() - pad * 2f) / kotlin.math.max(span, (mapMaxZ - mapMinZ).coerceAtLeast(1f))
        val offsetX = (minimapRect.width() - span * scale) * 0.5f
        return minimapRect.left + offsetX + (wx - mapMinX) * scale
    }

    private fun mapY(wz: Float): Float {
        val pad = minimapRect.height() * 0.14f
        val span = (mapMaxZ - mapMinZ).coerceAtLeast(1f)
        val scale = (minimapRect.height() - pad * 2f) / kotlin.math.max((mapMaxX - mapMinX).coerceAtLeast(1f), span)
        val offsetY = (minimapRect.height() - span * scale) * 0.5f
        return minimapRect.top + offsetY + (wz - mapMinZ) * scale
    }

    private fun drawMinimap(canvas: Canvas) {
        ensureMinimapCache()
        canvas.drawRoundRect(minimapRect, 12f, 12f, panelPaint)
        canvas.drawRoundRect(minimapRect, 12f, 12f, borderPaint)
        canvas.drawPath(minimapPath, trackMapPaint)

        for (car in engine.cars) {
            val cx = mapX(car.x)
            val cy = mapY(car.z)
            dotPaint.color = if (car.isPlayer) Color.rgb(255, 210, 20) else Color.rgb(90, 175, 255)
            canvas.drawCircle(cx, cy, if (car.isPlayer) 7.5f else 5.5f, dotPaint)
        }
    }

    private fun drawTopTelemetry(canvas: Canvas, player: com.lumen.rally3d.game.CarState, w: Float, h: Float) {
        val boxW = w * 0.34f
        val boxH = h * 0.125f
        val box = RectF(w * 0.5f - boxW * 0.5f, h * 0.03f, w * 0.5f + boxW * 0.5f, h * 0.03f + boxH)
        canvas.drawRoundRect(box, 12f, 12f, panelPaint)
        canvas.drawRoundRect(box, 12f, 12f, borderPaint)

        textPaint.textSize = h * 0.038f
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = Color.WHITE
        val posLabel = if (engine.mode == GameMode.TIME_TRIAL) {
            "TIME TRIAL"
        } else {
            "POS ${engine.playerPosition}/${engine.cars.size}"
        }
        canvas.drawText(posLabel, box.left + 18f, box.top + h * 0.048f, textPaint)

        textPaint.textAlign = Paint.Align.RIGHT
        val lapDisp = player.currentLap.coerceAtMost(engine.trackSpline.spec.laps)
        canvas.drawText("LAP $lapDisp/${engine.trackSpline.spec.laps}", box.right - 18f, box.top + h * 0.048f, textPaint)

        accentTextPaint.textSize = h * 0.035f
        accentTextPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("TIME ${formatTime(engine.raceElapsedMs)}", box.left + 18f, box.bottom - 14f, accentTextPaint)

        accentTextPaint.textAlign = Paint.Align.RIGHT
        val bestStr = if (player.bestLapMs > 0L) formatTime(player.bestLapMs) else "--:--.--"
        canvas.drawText("BEST $bestStr", box.right - 18f, box.bottom - 14f, accentTextPaint)
    }

    private fun drawTopButtons(canvas: Canvas, h: Float) {
        canvas.drawRoundRect(camRect, 10f, 10f, panelPaint)
        canvas.drawRoundRect(camRect, 10f, 10f, borderPaint)
        canvas.drawRoundRect(pauseRect, 10f, 10f, panelPaint)
        canvas.drawRoundRect(pauseRect, 10f, 10f, borderPaint)

        textPaint.textSize = h * 0.032f
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.WHITE
        canvas.drawText("CAM", camRect.centerX(), camRect.centerY() + h * 0.012f, textPaint)
        canvas.drawText("II", pauseRect.centerX(), pauseRect.centerY() + h * 0.012f, textPaint)
    }

    private fun drawSpeedometer(canvas: Canvas, player: com.lumen.rally3d.game.CarState, w: Float, h: Float) {
        val boxW = w * 0.20f
        val boxH = h * 0.145f
        val pad = h * 0.035f
        val box = RectF(
            w * 0.5f - boxW * 0.5f,
            h - pad - boxH,
            w * 0.5f + boxW * 0.5f,
            h - pad
        )
        canvas.drawRoundRect(box, 12f, 12f, panelPaint)
        canvas.drawRoundRect(box, 12f, 12f, borderPaint)

        val useMph = useMphProvider()
        val speedVal = if (useMph) (player.speedKmh * 0.621371f).toInt() else player.speedKmh.toInt()
        val unit = if (useMph) "MPH" else "KM/H"
        val gearLabel = if (player.gear == 0) "R" else player.gear.toString()

        textPaint.textSize = h * 0.068f
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = Color.WHITE
        canvas.drawText(speedVal.toString().padStart(3, ' '), box.left + 16f, box.top + h * 0.078f, textPaint)

        accentTextPaint.textSize = h * 0.028f
        accentTextPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("$unit  G:$gearLabel", box.right - 14f, box.top + h * 0.066f, accentTextPaint)

        // Retro segmented RPM bar
        val barRect = RectF(box.left + 16f, box.bottom - 24f, box.right - 16f, box.bottom - 10f)
        canvas.drawRoundRect(barRect, 4f, 4f, rpmBgPaint)
        val segments = 12
        val activeSegs = (player.rpmNormalized * segments).toInt().coerceIn(0, segments)
        val segW = (barRect.width() - (segments - 1) * 3f) / segments
        for (i in 0 until activeSegs) {
            val sx = barRect.left + i * (segW + 3f)
            dotPaint.color = when {
                i >= 9 -> Color.rgb(255, 50, 40)
                i >= 6 -> Color.rgb(255, 200, 24)
                else -> Color.rgb(65, 230, 85)
            }
            canvas.drawRect(sx, barRect.top + 2f, sx + segW, barRect.bottom - 2f, dotPaint)
        }
    }

    private fun drawTouchButtons(canvas: Canvas, h: Float) {
        textPaint.textSize = h * 0.055f
        textPaint.textAlign = Paint.Align.CENTER

        if (!tiltEnabledProvider()) {
            drawButton(canvas, leftRect, "<", touchSteer < -0.5f, Color.rgb(35, 95, 195), h)
            drawButton(canvas, rightRect, ">", touchSteer > 0.5f, Color.rgb(35, 95, 195), h)
        }
        drawButton(canvas, brakeRect, "BRK", touchBrake > 0.5f, Color.rgb(195, 45, 45), h)
        drawButton(canvas, gasRect, "GAS", touchThrottle > 0.5f, Color.rgb(36, 165, 68), h)
    }

    private fun drawButton(canvas: Canvas, rect: RectF, label: String, pressed: Boolean, activeColor: Int, h: Float) {
        btnFillPaint.color = if (pressed) activeColor else Color.argb(150, 14, 28, 54)
        canvas.drawRoundRect(rect, 18f, 18f, btnFillPaint)
        canvas.drawRoundRect(rect, 18f, 18f, borderPaint)
        textPaint.color = Color.WHITE
        textPaint.textSize = if (label.length == 1) h * 0.075f else h * 0.042f
        canvas.drawText(label, rect.centerX(), rect.centerY() + textPaint.textSize * 0.34f, textPaint)
    }

    companion object {
        fun formatTime(ms: Long): String {
            val totalSec = ms / 1000
            val mins = totalSec / 60
            val secs = totalSec % 60
            val hundredths = (ms % 1000) / 10
            return String.format("%02d:%02d.%02d", mins, secs, hundredths)
        }
    }
}
