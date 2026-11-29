package com.lumen.rally3d.gfx

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.opengl.GLES20
import android.opengl.GLUtils
import com.lumen.rally3d.data.SurfaceTheme
import kotlin.random.Random

class TexturePack {
    var whiteTex: Int = 0
    var roadTex: Int = 0
    var groundTex: Int = 0
    var treeTex: Int = 0
    var rockTex: Int = 0
    var barrierTex: Int = 0
    var signLeftTex: Int = 0
    var signRightTex: Int = 0
    var gantryTex: Int = 0

    private val allTextures = mutableListOf<Int>()

    fun buildForTheme(theme: SurfaceTheme) {
        release()
        whiteTex = uploadBitmap(createWhiteBitmap(), repeat = true, nearest = true)
        roadTex = uploadBitmap(createRoadBitmap(theme), repeat = true, nearest = false)
        groundTex = uploadBitmap(createGroundBitmap(theme), repeat = true, nearest = false)
        treeTex = uploadBitmap(createTreeBitmap(theme), repeat = false, nearest = true)
        rockTex = uploadBitmap(createRockBitmap(theme), repeat = true, nearest = true)
        barrierTex = uploadBitmap(createBarrierBitmap(), repeat = true, nearest = true)
        signLeftTex = uploadBitmap(createTurnSignBitmap(left = true), repeat = false, nearest = true)
        signRightTex = uploadBitmap(createTurnSignBitmap(left = false), repeat = false, nearest = true)
        gantryTex = uploadBitmap(createGantryBitmap(), repeat = false, nearest = true)
    }

    fun release() {
        if (allTextures.isNotEmpty()) {
            val arr = allTextures.toIntArray()
            GLES20.glDeleteTextures(arr.size, arr, 0)
            allTextures.clear()
        }
    }

    private fun uploadBitmap(bmp: Bitmap, repeat: Boolean, nearest: Boolean): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
        val filter = if (nearest) GLES20.GL_NEAREST else GLES20.GL_LINEAR
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, filter)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, filter)
        val wrap = if (repeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        bmp.recycle()
        allTextures.add(id)
        return id
    }

    private fun createWhiteBitmap(): Bitmap {
        val b = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        b.eraseColor(Color.WHITE)
        return b
    }

    private fun createRoadBitmap(theme: SurfaceTheme): Bitmap {
        val w = 64
        val h = 64
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val rng = Random(theme.ordinal * 99 + 11)

        val (baseR, baseG, baseB) = when (theme) {
            SurfaceTheme.DIRT_GRASS -> Triple(138, 101, 64)
            SurfaceTheme.SAND_DESERT -> Triple(194, 152, 89)
            SurfaceTheme.NIGHT_GRAVEL -> Triple(68, 72, 82)
            SurfaceTheme.FROST_MIST -> Triple(158, 168, 178)
            SurfaceTheme.HAZE_MUD -> Triple(102, 82, 62)
            SurfaceTheme.SNOW_BLIZZARD -> Triple(208, 218, 230)
            SurfaceTheme.DARK_CANYON -> Triple(84, 68, 60)
            SurfaceTheme.CLAY_DIRT -> Triple(162, 84, 48)
            SurfaceTheme.NORDIC_SUMMER -> Triple(148, 128, 102)
            SurfaceTheme.ALPINE_SNOW -> Triple(186, 198, 212)
            SurfaceTheme.RED_SAND_CLIFF -> Triple(184, 112, 68)
            SurfaceTheme.GREEN_MOUNTAIN -> Triple(124, 108, 86)
        }

        for (y in 0 until h) {
            for (x in 0 until w) {
                val u = x.toFloat() / w
                // Subtle wheel ruts around u=0.30 and u=0.70, plus edge darkening
                val rut1 = kotlin.math.exp(-((u - 0.30f) * (u - 0.30f)) / 0.008f)
                val rut2 = kotlin.math.exp(-((u - 0.70f) * (u - 0.70f)) / 0.008f)
                val edge = if (u < 0.08f || u > 0.92f) 0.78f else 1.0f
                val rutShade = 1.0f - 0.14f * (rut1 + rut2)
                val noise = (rng.nextInt(25) - 12)
                val r = (baseR * rutShade * edge + noise).toInt().coerceIn(0, 255)
                val g = (baseG * rutShade * edge + noise).toInt().coerceIn(0, 255)
                val bl = (baseB * rutShade * edge + noise).toInt().coerceIn(0, 255)
                b.setPixel(x, y, Color.rgb(r, g, bl))
            }
        }
        return b
    }

    private fun createGroundBitmap(theme: SurfaceTheme): Bitmap {
        val w = 64
        val h = 64
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val rng = Random(theme.ordinal * 131 + 5)

        val (baseR, baseG, baseB) = when (theme) {
            SurfaceTheme.DIRT_GRASS, SurfaceTheme.GREEN_MOUNTAIN -> Triple(54, 118, 46)
            SurfaceTheme.SAND_DESERT -> Triple(212, 174, 106)
            SurfaceTheme.NIGHT_GRAVEL -> Triple(24, 42, 28)
            SurfaceTheme.FROST_MIST -> Triple(126, 152, 146)
            SurfaceTheme.HAZE_MUD -> Triple(66, 86, 54)
            SurfaceTheme.SNOW_BLIZZARD, SurfaceTheme.ALPINE_SNOW -> Triple(228, 238, 248)
            SurfaceTheme.DARK_CANYON -> Triple(62, 46, 52)
            SurfaceTheme.CLAY_DIRT -> Triple(84, 114, 52)
            SurfaceTheme.NORDIC_SUMMER -> Triple(68, 134, 54)
            SurfaceTheme.RED_SAND_CLIFF -> Triple(172, 96, 58)
        }

        for (y in 0 until h) {
            for (x in 0 until w) {
                val n = rng.nextInt(28) - 14
                val checker = if (((x / 8) + (y / 8)) % 2 == 0) 4 else -4
                val r = (baseR + n + checker).coerceIn(0, 255)
                val g = (baseG + n + checker).coerceIn(0, 255)
                val bl = (baseB + n + checker).coerceIn(0, 255)
                b.setPixel(x, y, Color.rgb(r, g, bl))
            }
        }
        return b
    }

    private fun createTreeBitmap(theme: SurfaceTheme): Bitmap {
        val s = 64
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        b.eraseColor(Color.TRANSPARENT)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        val isDesert = theme == SurfaceTheme.SAND_DESERT || theme == SurfaceTheme.RED_SAND_CLIFF
        val isSnow = theme == SurfaceTheme.SNOW_BLIZZARD || theme == SurfaceTheme.ALPINE_SNOW || theme == SurfaceTheme.FROST_MIST

        if (isDesert) {
            // Saguaro cactus / desert shrub
            p.color = Color.rgb(46, 114, 52)
            c.drawRect(27f, 16f, 37f, 62f, p)
            c.drawRect(15f, 26f, 27f, 34f, p)
            c.drawRect(15f, 14f, 22f, 34f, p)
            c.drawRect(37f, 30f, 49f, 38f, p)
            c.drawRect(42f, 18f, 49f, 38f, p)
            p.color = Color.rgb(66, 140, 72)
            c.drawRect(29f, 18f, 33f, 60f, p)
        } else {
            // Classic J2ME layered pine / rally tree
            p.color = Color.rgb(88, 56, 32)
            c.drawRect(27f, 46f, 37f, 63f, p)

            val leafDark = if (isSnow) Color.rgb(34, 78, 56) else Color.rgb(26, 84, 34)
            val leafLight = if (isSnow) Color.rgb(218, 234, 246) else Color.rgb(46, 126, 48)

            val layers = listOf(
                Triple(48f, 24f, 22f),
                Triple(36f, 16f, 18f),
                Triple(24f, 6f, 13f)
            )
            for ((botY, topY, halfW) in layers) {
                p.color = leafDark
                val path = Path().apply {
                    moveTo(32f, topY)
                    lineTo(32f - halfW, botY)
                    lineTo(32f + halfW, botY)
                    close()
                }
                c.drawPath(path, p)

                p.color = leafLight
                val highlight = Path().apply {
                    moveTo(32f, topY + 1f)
                    lineTo(32f - halfW * 0.6f, topY + (botY - topY) * 0.45f)
                    lineTo(32f + halfW * 0.6f, topY + (botY - topY) * 0.45f)
                    close()
                }
                c.drawPath(highlight, p)
            }
        }
        return b
    }

    private fun createRockBitmap(theme: SurfaceTheme): Bitmap {
        val s = 32
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val rng = Random(77)
        val isRed = theme == SurfaceTheme.RED_SAND_CLIFF || theme == SurfaceTheme.SAND_DESERT
        for (y in 0 until s) {
            for (x in 0 until s) {
                val n = rng.nextInt(32) - 16
                val r = ((if (isRed) 148 else 112) + n).coerceIn(0, 255)
                val g = ((if (isRed) 92 else 110) + n).coerceIn(0, 255)
                val bl = ((if (isRed) 68 else 108) + n).coerceIn(0, 255)
                b.setPixel(x, y, Color.rgb(r, g, bl))
            }
        }
        return b
    }

    private fun createBarrierBitmap(): Bitmap {
        val w = 64
        val h = 32
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint()
        c.drawColor(Color.WHITE)
        p.color = Color.rgb(218, 28, 28)
        for (x in -32 until 96 step 32) {
            val path = Path().apply {
                moveTo(x.toFloat(), 0f)
                lineTo((x + 16).toFloat(), 0f)
                lineTo((x + 28).toFloat(), h.toFloat())
                lineTo((x + 12).toFloat(), h.toFloat())
                close()
            }
            c.drawPath(path, p)
        }
        p.color = Color.rgb(60, 60, 60)
        c.drawRect(0f, 0f, w.toFloat(), 3f, p)
        c.drawRect(0f, h - 3f, w.toFloat(), h.toFloat(), p)
        return b
    }

    private fun createTurnSignBitmap(left: Boolean): Bitmap {
        val s = 64
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        b.eraseColor(Color.TRANSPARENT)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Wooden post
        p.color = Color.rgb(110, 74, 42)
        c.drawRect(29f, 36f, 35f, 63f, p)
        // Yellow sign board
        p.color = Color.rgb(255, 206, 16)
        c.drawRect(8f, 8f, 56f, 38f, p)
        p.color = Color.BLACK
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f
        c.drawRect(9f, 9f, 55f, 37f, p)
        // Chevron arrow
        p.style = Paint.Style.FILL
        val path = Path()
        if (left) {
            path.moveTo(16f, 23f)
            path.lineTo(32f, 13f)
            path.lineTo(38f, 13f)
            path.lineTo(24f, 23f)
            path.lineTo(38f, 33f)
            path.lineTo(32f, 33f)
        } else {
            path.moveTo(48f, 23f)
            path.lineTo(32f, 13f)
            path.lineTo(26f, 13f)
            path.lineTo(40f, 23f)
            path.lineTo(26f, 33f)
            path.lineTo(32f, 33f)
        }
        path.close()
        c.drawPath(path, p)
        return b
    }

    private fun createGantryBitmap(): Bitmap {
        val w = 128
        val h = 32
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(Color.rgb(18, 34, 68))

        // Top & bottom checkered strip
        for (x in 0 until w step 8) {
            val white = (x / 8) % 2 == 0
            p.color = if (white) Color.WHITE else Color.rgb(20, 20, 24)
            c.drawRect(x.toFloat(), 0f, (x + 8).toFloat(), 6f, p)
            c.drawRect(x.toFloat(), 26f, (x + 8).toFloat(), 32f, p)
        }
        p.color = Color.rgb(255, 118, 12)
        p.textSize = 15f
        p.isFakeBoldText = true
        p.textAlign = Paint.Align.CENTER
        c.drawText("RALLY 3D", w / 2f, 21f, p)
        return b
    }
}
