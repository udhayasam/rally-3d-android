package com.lumen.rally3d.gfx

import android.graphics.Color
import android.opengl.GLES20
import com.lumen.rally3d.data.CarSpec
import com.lumen.rally3d.game.TrackSpline
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class GlMesh(vertices: FloatArray) {
    val vertexCount: Int = vertices.size / FLOATS_PER_VERTEX
    private val vboId: Int

    init {
        val buffer: FloatBuffer = ByteBuffer
            .allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(vertices)
        buffer.position(0)

        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        vboId = ids[0]
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, vertices.size * 4, buffer, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    fun draw(shader: LitFogShader) {
        if (vertexCount == 0) return
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)

        GLES20.glEnableVertexAttribArray(shader.aPosition)
        GLES20.glVertexAttribPointer(shader.aPosition, 3, GLES20.GL_FLOAT, false, STRIDE_BYTES, 0)

        GLES20.glEnableVertexAttribArray(shader.aNormal)
        GLES20.glVertexAttribPointer(shader.aNormal, 3, GLES20.GL_FLOAT, false, STRIDE_BYTES, 3 * 4)

        GLES20.glEnableVertexAttribArray(shader.aTexCoord)
        GLES20.glVertexAttribPointer(shader.aTexCoord, 2, GLES20.GL_FLOAT, false, STRIDE_BYTES, 6 * 4)

        GLES20.glEnableVertexAttribArray(shader.aColor)
        GLES20.glVertexAttribPointer(shader.aColor, 4, GLES20.GL_FLOAT, false, STRIDE_BYTES, 8 * 4)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    fun release() {
        val ids = intArrayOf(vboId)
        GLES20.glDeleteBuffers(1, ids, 0)
    }

    companion object {
        const val FLOATS_PER_VERTEX = 12
        const val STRIDE_BYTES = FLOATS_PER_VERTEX * 4
    }
}

class TrackSceneMeshes(
    val roadMesh: GlMesh,
    val groundMesh: GlMesh,
    val barrierMesh: GlMesh,
    val treeMesh: GlMesh,
    val rockMesh: GlMesh,
    val signLeftMesh: GlMesh,
    val signRightMesh: GlMesh,
    val gantryMesh: GlMesh,
    val postMesh: GlMesh
) {
    fun release() {
        roadMesh.release()
        groundMesh.release()
        barrierMesh.release()
        treeMesh.release()
        rockMesh.release()
        signLeftMesh.release()
        signRightMesh.release()
        gantryMesh.release()
        postMesh.release()
    }
}

class CarMeshes(
    val bodyMesh: GlMesh,
    val brakeLightsMesh: GlMesh,
    val headlightsMesh: GlMesh,
    val wheelMesh: GlMesh
) {
    fun release() {
        bodyMesh.release()
        brakeLightsMesh.release()
        headlightsMesh.release()
        wheelMesh.release()
    }
}

object MeshBuilder {
    private class MeshAcc {
        private var data = FloatArray(4096)
        private var count = 0

        fun addVertex(
            x: Float, y: Float, z: Float,
            nx: Float, ny: Float, nz: Float,
            u: Float, v: Float,
            r: Float, g: Float, b: Float, a: Float = 1f
        ) {
            if (count + 12 >= data.size) {
                data = data.copyOf(data.size * 2)
            }
            data[count++] = x
            data[count++] = y
            data[count++] = z
            data[count++] = nx
            data[count++] = ny
            data[count++] = nz
            data[count++] = u
            data[count++] = v
            data[count++] = r
            data[count++] = g
            data[count++] = b
            data[count++] = a
        }

        fun addQuad(
            x0: Float, y0: Float, z0: Float, u0: Float, v0: Float,
            x1: Float, y1: Float, z1: Float, u1: Float, v1: Float,
            x2: Float, y2: Float, z2: Float, u2: Float, v2: Float,
            x3: Float, y3: Float, z3: Float, u3: Float, v3: Float,
            nx: Float, ny: Float, nz: Float,
            r: Float, g: Float, b: Float, a: Float = 1f
        ) {
            addVertex(x0, y0, z0, nx, ny, nz, u0, v0, r, g, b, a)
            addVertex(x1, y1, z1, nx, ny, nz, u1, v1, r, g, b, a)
            addVertex(x2, y2, z2, nx, ny, nz, u2, v2, r, g, b, a)

            addVertex(x0, y0, z0, nx, ny, nz, u0, v0, r, g, b, a)
            addVertex(x2, y2, z2, nx, ny, nz, u2, v2, r, g, b, a)
            addVertex(x3, y3, z3, nx, ny, nz, u3, v3, r, g, b, a)
        }

        fun addBox(
            cx: Float, cy: Float, cz: Float,
            hx: Float, hy: Float, hz: Float,
            color: Int
        ) {
            val r = Color.red(color) / 255f
            val g = Color.green(color) / 255f
            val b = Color.blue(color) / 255f
            val x0 = cx - hx; val x1 = cx + hx
            val y0 = cy - hy; val y1 = cy + hy
            val z0 = cz - hz; val z1 = cz + hz

            // Top
            addQuad(x0, y1, z1, 0f, 0f, x1, y1, z1, 1f, 0f, x1, y1, z0, 1f, 1f, x0, y1, z0, 0f, 1f, 0f, 1f, 0f, r, g, b)
            // Bottom
            addQuad(x0, y0, z0, 0f, 0f, x1, y0, z0, 1f, 0f, x1, y0, z1, 1f, 1f, x0, y0, z1, 0f, 1f, 0f, -1f, 0f, r * 0.6f, g * 0.6f, b * 0.6f)
            // Front (-Z)
            addQuad(x1, y0, z0, 0f, 1f, x0, y0, z0, 1f, 1f, x0, y1, z0, 1f, 0f, x1, y1, z0, 0f, 0f, 0f, 0f, -1f, r * 0.95f, g * 0.95f, b * 0.95f)
            // Back (+Z)
            addQuad(x0, y0, z1, 0f, 1f, x1, y0, z1, 1f, 1f, x1, y1, z1, 1f, 0f, x0, y1, z1, 0f, 0f, 0f, 0f, 1f, r * 0.85f, g * 0.85f, b * 0.85f)
            // Left (-X)
            addQuad(x0, y0, z0, 0f, 1f, x0, y0, z1, 1f, 1f, x0, y1, z1, 1f, 0f, x0, y1, z0, 0f, 0f, -1f, 0f, 0f, r * 0.9f, g * 0.9f, b * 0.9f)
            // Right (+X)
            addQuad(x1, y0, z1, 0f, 1f, x1, y0, z0, 1f, 1f, x1, y1, z0, 1f, 0f, x1, y1, z1, 0f, 0f, 1f, 0f, 0f, r * 0.9f, g * 0.9f, b * 0.9f)
        }

        fun toMesh(): GlMesh = GlMesh(data.copyOf(count))
    }

    fun buildTrackScene(spline: TrackSpline): TrackSceneMeshes {
        val roadAcc = MeshAcc()
        val groundAcc = MeshAcc()
        val barrierAcc = MeshAcc()
        val treeAcc = MeshAcc()
        val rockAcc = MeshAcc()
        val signLeftAcc = MeshAcc()
        val signRightAcc = MeshAcc()
        val gantryAcc = MeshAcc()
        val postAcc = MeshAcc()

        val samples = spline.samples
        val n = samples.size
        val hw = spline.spec.roadHalfWidth
        val shoulderW = hw + 4.2f
        val bankW = hw + 28f
        val isCanyon = spline.spec.theme == com.lumen.rally3d.data.SurfaceTheme.RED_SAND_CLIFF ||
            spline.spec.theme == com.lumen.rally3d.data.SurfaceTheme.DARK_CANYON

        val rng = Random(spline.spec.index * 503 + 19)

        for (i in 0 until n) {
            val s0 = samples[i]
            val nextIdx = (i + 1) % n
            val s1 = samples[nextIdx]

            val v0 = s0.dist * 0.14f
            val v1 = (if (nextIdx == 0) spline.totalLength else s1.dist) * 0.14f

            // Road surface quad
            roadAcc.addQuad(
                s0.x - s0.rx * hw, s0.y + 0.02f, s0.z - s0.rz * hw, 0f, v0,
                s0.x + s0.rx * hw, s0.y + 0.02f, s0.z + s0.rz * hw, 1f, v0,
                s1.x + s1.rx * hw, s1.y + 0.02f, s1.z + s1.rz * hw, 1f, v1,
                s1.x - s1.rx * hw, s1.y + 0.02f, s1.z - s1.rz * hw, 0f, v1,
                0f, 1f, 0f, 1f, 1f, 1f
            )

            // Flat shoulders + sloped outer terrain banks
            val bankLift0 = if (isCanyon) 6.5f + sin(i * 0.18f) * 2.5f else 2.2f + sin(i * 0.13f) * 1.4f
            val bankLift1 = if (isCanyon) 6.5f + sin((i + 1) * 0.18f) * 2.5f else 2.2f + sin((i + 1) * 0.13f) * 1.4f

            // Left flat shoulder
            groundAcc.addQuad(
                s0.x - s0.rx * shoulderW, s0.y, s0.z - s0.rz * shoulderW, 0f, v0 * 0.6f,
                s0.x - s0.rx * hw, s0.y, s0.z - s0.rz * hw, 0.5f, v0 * 0.6f,
                s1.x - s1.rx * hw, s1.y, s1.z - s1.rz * hw, 0.5f, v1 * 0.6f,
                s1.x - s1.rx * shoulderW, s1.y, s1.z - s1.rz * shoulderW, 0f, v1 * 0.6f,
                0f, 1f, 0f, 0.96f, 0.96f, 0.96f
            )
            // Right flat shoulder
            groundAcc.addQuad(
                s0.x + s0.rx * hw, s0.y, s0.z + s0.rz * hw, 0.5f, v0 * 0.6f,
                s0.x + s0.rx * shoulderW, s0.y, s0.z + s0.rz * shoulderW, 1f, v0 * 0.6f,
                s1.x + s1.rx * shoulderW, s1.y, s1.z + s1.rz * shoulderW, 1f, v1 * 0.6f,
                s1.x + s1.rx * hw, s1.y, s1.z + s1.rz * hw, 0.5f, v1 * 0.6f,
                0f, 1f, 0f, 0.96f, 0.96f, 0.96f
            )

            // Outer left bank
            groundAcc.addQuad(
                s0.x - s0.rx * bankW, s0.y + bankLift0, s0.z - s0.rz * bankW, 0f, v0 * 0.4f,
                s0.x - s0.rx * shoulderW, s0.y, s0.z - s0.rz * shoulderW, 2.5f, v0 * 0.4f,
                s1.x - s1.rx * shoulderW, s1.y, s1.z - s1.rz * shoulderW, 2.5f, v1 * 0.4f,
                s1.x - s1.rx * bankW, s1.y + bankLift1, s1.z - s1.rz * bankW, 0f, v1 * 0.4f,
                0.2f, 0.92f, 0f, 0.86f, 0.86f, 0.86f
            )
            // Outer right bank
            groundAcc.addQuad(
                s0.x + s0.rx * shoulderW, s0.y, s0.z + s0.rz * shoulderW, 0f, v0 * 0.4f,
                s0.x + s0.rx * bankW, s0.y + bankLift0, s0.z + s0.rz * bankW, 2.5f, v0 * 0.4f,
                s1.x + s1.rx * bankW, s1.y + bankLift1, s1.z + s1.rz * bankW, 2.5f, v1 * 0.4f,
                s1.x + s1.rx * shoulderW, s1.y, s1.z + s1.rz * shoulderW, 0f, v1 * 0.4f,
                -0.2f, 0.92f, 0f, 0.86f, 0.86f, 0.86f
            )

            // Barriers on outer edge of sharp turns
            if (abs(s0.curvature) > 0.16f) {
                val side = if (s0.curvature > 0f) -1f else 1f
                val bDist = hw + 3.6f
                val bx0 = s0.x + s0.rx * side * bDist
                val bz0 = s0.z + s0.rz * side * bDist
                val bx1 = s1.x + s1.rx * side * bDist
                val bz1 = s1.z + s1.rz * side * bDist
                barrierAcc.addQuad(
                    bx0, s0.y, bz0, 0f, 1f,
                    bx1, s1.y, bz1, 1f, 1f,
                    bx1, s1.y + 1.05f, bz1, 1f, 0f,
                    bx0, s0.y + 1.05f, bz0, 0f, 0f,
                    -s0.rx * side, 0.25f, -s0.rz * side, 1f, 1f, 1f
                )
            }

            // Night reflector posts every 10 samples
            if (i % 10 == 0) {
                for (side in listOf(-1f, 1f)) {
                    val px = s0.x + s0.rx * side * (hw + 0.9f)
                    val pz = s0.z + s0.rz * side * (hw + 0.9f)
                    postAcc.addBox(px, s0.y + 0.45f, pz, 0.12f, 0.45f, 0.12f, 0xFFE6E6E6.toInt())
                    val reflectorColor = if (side < 0) 0xFFFF3322.toInt() else 0xFFFFCC22.toInt()
                    postAcc.addBox(px, s0.y + 0.82f, pz, 0.15f, 0.10f, 0.15f, reflectorColor)
                }
            }

            // Turn signs ahead of sharp bends
            if (i % 18 == 0) {
                val ahead = samples[(i + 10) % n]
                if (abs(ahead.curvature) > 0.25f) {
                    val isRight = ahead.curvature > 0f
                    val side = if (isRight) -1f else 1f
                    val sx = s0.x + s0.rx * side * (hw + 2.5f)
                    val sz = s0.z + s0.rz * side * (hw + 2.5f)
                    val targetAcc = if (isRight) signRightAcc else signLeftAcc
                    addBillboardCross(targetAcc, sx, s0.y, sz, 2.1f, 2.4f)
                }
            }

            // Roadside trees & boulders
            if (i % 3 == 0 && i > 4 && i < n - 4) {
                for (side in listOf(-1f, 1f)) {
                    if (rng.nextFloat() < 0.72f) {
                        val lat = shoulderW + 2.2f + rng.nextFloat() * 14f
                        val px = s0.x + s0.rx * side * lat
                        val pz = s0.z + s0.rz * side * lat
                        val py = s0.y + 0.8f
                        if (rng.nextFloat() < 0.82f) {
                            val hTree = 4.8f + rng.nextFloat() * 3.0f
                            val wTree = 2.8f + rng.nextFloat() * 1.4f
                            addBillboardCross(treeAcc, px, py, pz, wTree, hTree)
                        } else {
                            val rSize = 0.9f + rng.nextFloat() * 1.1f
                            rockAcc.addBox(px, py + rSize * 0.4f, pz, rSize, rSize * 0.7f, rSize, 0xFFCCCCCC.toInt())
                        }
                    }
                }
            }
        }

        // Start / Finish Gantry at sample 0
        val start = samples[0]
        val gw = hw + 1.1f
        val leftX = start.x - start.rx * gw
        val leftZ = start.z - start.rz * gw
        val rightX = start.x + start.rx * gw
        val rightZ = start.z + start.rz * gw
        postAcc.addBox(leftX, start.y + 2.7f, leftZ, 0.35f, 2.7f, 0.35f, 0xFFDDDDDD.toInt())
        postAcc.addBox(rightX, start.y + 2.7f, rightZ, 0.35f, 2.7f, 0.35f, 0xFFDDDDDD.toInt())
        // Overhead banner (double-sided)
        gantryAcc.addQuad(
            leftX, start.y + 4.1f, leftZ, 0f, 1f,
            rightX, start.y + 4.1f, rightZ, 1f, 1f,
            rightX, start.y + 5.6f, rightZ, 1f, 0f,
            leftX, start.y + 5.6f, leftZ, 0f, 0f,
            -start.tx, 0f, -start.tz, 1f, 1f, 1f
        )
        gantryAcc.addQuad(
            rightX, start.y + 4.1f, rightZ, 0f, 1f,
            leftX, start.y + 4.1f, leftZ, 1f, 1f,
            leftX, start.y + 5.6f, leftZ, 1f, 0f,
            rightX, start.y + 5.6f, rightZ, 0f, 0f,
            start.tx, 0f, start.tz, 1f, 1f, 1f
        )

        return TrackSceneMeshes(
            roadMesh = roadAcc.toMesh(),
            groundMesh = groundAcc.toMesh(),
            barrierMesh = barrierAcc.toMesh(),
            treeMesh = treeAcc.toMesh(),
            rockMesh = rockAcc.toMesh(),
            signLeftMesh = signLeftAcc.toMesh(),
            signRightMesh = signRightAcc.toMesh(),
            gantryMesh = gantryAcc.toMesh(),
            postMesh = postAcc.toMesh()
        )
    }

    private fun addBillboardCross(acc: MeshAcc, x: Float, y: Float, z: Float, width: Float, height: Float) {
        val hw = width * 0.5f
        acc.addQuad(
            x - hw, y, z, 0f, 1f,
            x + hw, y, z, 1f, 1f,
            x + hw, y + height, z, 1f, 0f,
            x - hw, y + height, z, 0f, 0f,
            0f, 0.4f, 0.9f, 1f, 1f, 1f
        )
        acc.addQuad(
            x, y, z - hw, 0f, 1f,
            x, y, z + hw, 1f, 1f,
            x, y + height, z + hw, 1f, 0f,
            x, y + height, z - hw, 0f, 0f,
            0.9f, 0.4f, 0f, 1f, 1f, 1f
        )
    }

    fun buildCarMeshes(spec: CarSpec): CarMeshes {
        val body = MeshAcc()
        val brakes = MeshAcc()
        val lights = MeshAcc()
        val wheel = MeshAcc()

        // Main lower chassis (facing -Z)
        body.addBox(0f, 0.55f, 0f, 0.92f, 0.30f, 2.02f, spec.bodyColor)
        // Front bumper & grill
        body.addBox(0f, 0.38f, -2.02f, 0.88f, 0.16f, 0.08f, spec.accentColor)
        // Rear bumper & mudflaps
        body.addBox(0f, 0.38f, 2.02f, 0.88f, 0.16f, 0.08f, spec.accentColor)
        // Cabin / roof
        body.addBox(0f, 1.02f, 0.18f, 0.76f, 0.24f, 0.98f, spec.bodyColor)
        // Front & rear windshields (dark tinted glass)
        body.addBox(0f, 0.98f, -0.78f, 0.70f, 0.19f, 0.10f, 0xFF1A2838.toInt())
        body.addBox(0f, 0.98f, 1.14f, 0.68f, 0.19f, 0.08f, 0xFF1A2838.toInt())
        // Side windows
        body.addBox(-0.77f, 1.00f, 0.18f, 0.02f, 0.16f, 0.74f, 0xFF1A2838.toInt())
        body.addBox(0.77f, 1.00f, 0.18f, 0.02f, 0.16f, 0.74f, 0xFF1A2838.toInt())

        // Racing stripes across hood & roof
        body.addBox(-0.22f, 0.86f, -1.35f, 0.14f, 0.015f, 0.62f, spec.stripeColor)
        body.addBox(0.22f, 0.86f, -1.35f, 0.14f, 0.015f, 0.62f, spec.stripeColor)
        body.addBox(-0.22f, 1.265f, 0.18f, 0.14f, 0.015f, 0.96f, spec.stripeColor)
        body.addBox(0.22f, 1.265f, 0.18f, 0.14f, 0.015f, 0.96f, spec.stripeColor)
        // Side rally door trim
        body.addBox(-0.93f, 0.56f, 0.05f, 0.015f, 0.11f, 1.35f, spec.stripeColor)
        body.addBox(0.93f, 0.56f, 0.05f, 0.015f, 0.11f, 1.35f, spec.stripeColor)

        if (spec.hasHoodScoop) {
            body.addBox(0f, 0.90f, -1.25f, 0.24f, 0.06f, 0.28f, spec.accentColor)
        }
        if (spec.hasRearWing) {
            body.addBox(-0.62f, 1.05f, 1.80f, 0.05f, 0.22f, 0.10f, spec.accentColor)
            body.addBox(0.62f, 1.05f, 1.80f, 0.05f, 0.22f, 0.10f, spec.accentColor)
            body.addBox(0f, 1.26f, 1.84f, 0.88f, 0.04f, 0.22f, spec.bodyColor)
        }

        // Taillights
        brakes.addBox(-0.64f, 0.62f, 2.03f, 0.22f, 0.09f, 0.03f, 0xFFFFFFFF.toInt())
        brakes.addBox(0.64f, 0.62f, 2.03f, 0.22f, 0.09f, 0.03f, 0xFFFFFFFF.toInt())

        // Headlights
        lights.addBox(-0.64f, 0.60f, -2.03f, 0.20f, 0.09f, 0.03f, 0xFFFFEEAA.toInt())
        lights.addBox(0.64f, 0.60f, -2.03f, 0.20f, 0.09f, 0.03f, 0xFFFFEEAA.toInt())

        // Single wheel mesh centered at origin (tire + alloy hub)
        wheel.addBox(0f, 0f, 0f, 0.18f, 0.34f, 0.34f, 0xFF16181C.toInt())
        wheel.addBox(0f, 0f, 0f, 0.195f, 0.18f, 0.18f, 0xFFC8CED6.toInt())

        return CarMeshes(
            bodyMesh = body.toMesh(),
            brakeLightsMesh = brakes.toMesh(),
            headlightsMesh = lights.toMesh(),
            wheelMesh = wheel.toMesh()
        )
    }

    fun buildParticleBoxMesh(): GlMesh {
        val acc = MeshAcc()
        acc.addBox(0f, 0f, 0f, 0.5f, 0.5f, 0.5f, Color.WHITE)
        return acc.toMesh()
    }
}
