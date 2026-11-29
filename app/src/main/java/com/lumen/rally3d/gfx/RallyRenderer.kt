package com.lumen.rally3d.gfx

import android.graphics.Color
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.lumen.rally3d.data.CarCatalog
import com.lumen.rally3d.data.CarId
import com.lumen.rally3d.data.CarSpec
import com.lumen.rally3d.data.TrackCatalog
import com.lumen.rally3d.data.TrackSpec
import com.lumen.rally3d.game.CarInput
import com.lumen.rally3d.game.CarState
import com.lumen.rally3d.game.RaceEngine
import com.lumen.rally3d.game.RacePhase
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

class RallyRenderer(
    private val engine: RaceEngine,
    private val inputProvider: () -> CarInput,
    private val useBumperCamProvider: () -> Boolean,
    private val onFrameUpdate: (dt: Float) -> Unit
) : GLSurfaceView.Renderer {

    private lateinit var litShader: LitFogShader
    private lateinit var skyShader: SkyShader
    private val textures = TexturePack()

    private val carMeshesMap = HashMap<CarId, CarMeshes>()
    private var trackScene: TrackSceneMeshes? = null
    private var particleMesh: GlMesh? = null
    private var currentTrackSpec: TrackSpec = TrackCatalog.tracks.first()

    @Volatile
    private var pendingTrackSpec: TrackSpec? = null

    @Volatile
    var showroomCar: CarSpec = CarCatalog.cars.first()

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)

    private var camX = 0f
    private var camY = 4f
    private var camZ = 10f
    private var camLookX = 0f
    private var camLookY = 1f
    private var camLookZ = 0f
    private var camInitialized = false

    private var lastTimeNs = System.nanoTime()
    private var showroomAngle = 0f

    private var skyBuffer: FloatBuffer? = null

    fun requestTrackVisuals(spec: TrackSpec) {
        pendingTrackSpec = spec
        camInitialized = false
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        litShader = LitFogShader()
        skyShader = SkyShader()
        particleMesh = MeshBuilder.buildParticleBoxMesh()

        CarCatalog.cars.forEach { spec ->
            carMeshesMap[spec.id] = MeshBuilder.buildCarMeshes(spec)
        }

        rebuildTrackVisuals(currentTrackSpec)
        lastTimeNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 56f, aspect, 0.4f, 220f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastTimeNs) / 1_000_000_000.0f).coerceIn(0.001f, 0.05f)
        lastTimeNs = now

        val pending = pendingTrackSpec
        if (pending != null) {
            pendingTrackSpec = null
            rebuildTrackVisuals(pending)
        }

        val input = inputProvider()
        engine.update(dt, input)
        onFrameUpdate(dt)

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        drawSkyBackdrop()

        if (engine.phase == RacePhase.SHOWROOM) {
            renderShowroom(dt)
        } else {
            renderRace(dt)
        }
    }

    private fun rebuildTrackVisuals(spec: TrackSpec) {
        currentTrackSpec = spec
        textures.buildForTheme(spec.theme)
        trackScene?.release()
        trackScene = MeshBuilder.buildTrackScene(engine.trackSpline)
        buildSkyBuffer(spec.skyTopColor, spec.skyHorizonColor)
    }

    private fun buildSkyBuffer(topColor: Int, horizonColor: Int) {
        val tr = Color.red(topColor) / 255f
        val tg = Color.green(topColor) / 255f
        val tb = Color.blue(topColor) / 255f
        val hr = Color.red(horizonColor) / 255f
        val hg = Color.green(horizonColor) / 255f
        val hb = Color.blue(horizonColor) / 255f

        val verts = floatArrayOf(
            -1f,  1f, tr, tg, tb, 1f,
            -1f, -0.15f, hr, hg, hb, 1f,
             1f, -0.15f, hr, hg, hb, 1f,
            -1f,  1f, tr, tg, tb, 1f,
             1f, -0.15f, hr, hg, hb, 1f,
             1f,  1f, tr, tg, tb, 1f,
            // Lower fill below horizon
            -1f, -0.15f, hr * 0.85f, hg * 0.85f, hb * 0.85f, 1f,
            -1f, -1f, hr * 0.7f, hg * 0.7f, hb * 0.7f, 1f,
             1f, -1f, hr * 0.7f, hg * 0.7f, hb * 0.7f, 1f,
            -1f, -0.15f, hr * 0.85f, hg * 0.85f, hb * 0.85f, 1f,
             1f, -1f, hr * 0.7f, hg * 0.7f, hb * 0.7f, 1f,
             1f, -0.15f, hr * 0.85f, hg * 0.85f, hb * 0.85f, 1f
        )
        skyBuffer = ByteBuffer.allocateDirect(verts.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(verts)
            .apply { position(0) }
    }

    private fun drawSkyBackdrop() {
        val buf = skyBuffer ?: return
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glUseProgram(skyShader.programId)

        buf.position(0)
        GLES20.glEnableVertexAttribArray(skyShader.aPosition)
        GLES20.glVertexAttribPointer(skyShader.aPosition, 2, GLES20.GL_FLOAT, false, 6 * 4, buf)

        buf.position(2)
        GLES20.glEnableVertexAttribArray(skyShader.aColor)
        GLES20.glVertexAttribPointer(skyShader.aColor, 4, GLES20.GL_FLOAT, false, 6 * 4, buf)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 12)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
    }

    private fun renderShowroom(dt: Float) {
        showroomAngle = (showroomAngle + dt * 36f) % 360f
        val rad = Math.toRadians(showroomAngle.toDouble()).toFloat()
        camX = sin(rad) * 5.6f
        camY = 2.2f
        camZ = cos(rad) * 5.6f
        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, 0f, 0.65f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        setupCommonShaderUniforms(null)

        // Small showroom pedestal under car
        val fakeCar = CarState(0, "Showroom", showroomCar, true)
        drawCar(fakeCar)
    }

    private fun renderRace(dt: Float) {
        val player = engine.playerCar() ?: return
        val fx = sin(player.headingRad)
        val fz = -cos(player.headingRad)

        val bumperCam = useBumperCamProvider()
        if (bumperCam) {
            camX = player.x + fx * 1.1f
            camY = player.y + 1.25f
            camZ = player.z + fz * 1.1f
            camLookX = player.x + fx * 16f
            camLookY = player.y + 1.15f
            camLookZ = player.z + fz * 16f
        } else {
            val targetX = player.x - fx * 7.6f
            val targetY = player.y + 3.25f
            val targetZ = player.z - fz * 7.6f
            val lookX = player.x + fx * 8.5f
            val lookY = player.y + 1.25f
            val lookZ = player.z + fz * 8.5f

            if (!camInitialized) {
                camX = targetX; camY = targetY; camZ = targetZ
                camLookX = lookX; camLookY = lookY; camLookZ = lookZ
                camInitialized = true
            } else {
                val posLerp = (10f * dt).coerceAtMost(1f)
                val lookLerp = (14f * dt).coerceAtMost(1f)
                camX += (targetX - camX) * posLerp
                camY += (targetY - camY) * posLerp
                camZ += (targetZ - camZ) * posLerp
                camLookX += (lookX - camLookX) * lookLerp
                camLookY += (lookY - camLookY) * lookLerp
                camLookZ += (lookZ - camLookZ) * lookLerp
            }
        }

        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, camLookX, camLookY, camLookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        setupCommonShaderUniforms(player)

        val scene = trackScene
        if (scene != null) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
            GLES20.glUniformMatrix4fv(litShader.uModelMatrix, 1, false, modelMatrix, 0)
            GLES20.glUniformMatrix4fv(litShader.uMvpMatrix, 1, false, mvpMatrix, 0)
            GLES20.glUniform4f(litShader.uTintColor, 1f, 1f, 1f, 1f)

            drawMeshWithTex(scene.groundMesh, textures.groundTex)
            drawMeshWithTex(scene.roadMesh, textures.roadTex)
            drawMeshWithTex(scene.rockMesh, textures.rockTex)
            drawMeshWithTex(scene.postMesh, textures.whiteTex)

            // Double-sided billboards & signs & barriers
            GLES20.glDisable(GLES20.GL_CULL_FACE)
            drawMeshWithTex(scene.barrierMesh, textures.barrierTex)
            drawMeshWithTex(scene.treeMesh, textures.treeTex)
            drawMeshWithTex(scene.signLeftMesh, textures.signLeftTex)
            drawMeshWithTex(scene.signRightMesh, textures.signRightTex)
            drawMeshWithTex(scene.gantryMesh, textures.gantryTex)
            GLES20.glEnable(GLES20.GL_CULL_FACE)
        }

        for (car in engine.cars) {
            if (bumperCam && car.isPlayer) continue
            drawCar(car)
        }

        drawParticles()
    }

    private fun setupCommonShaderUniforms(player: CarState?) {
        GLES20.glUseProgram(litShader.programId)

        GLES20.glUniform3f(litShader.uCameraPos, camX, camY, camZ)
        if (currentTrackSpec.isNight) {
            GLES20.glUniform3f(litShader.uSunDir, 0.3f, 0.8f, 0.4f)
            GLES20.glUniform3f(litShader.uAmbientColor, 0.16f, 0.20f, 0.32f)
        } else {
            GLES20.glUniform3f(litShader.uSunDir, 0.45f, 0.85f, 0.35f)
            GLES20.glUniform3f(litShader.uAmbientColor, 0.42f, 0.44f, 0.46f)
        }

        val fog = currentTrackSpec.fogColor
        GLES20.glUniform3f(
            litShader.uFogColor,
            Color.red(fog) / 255f,
            Color.green(fog) / 255f,
            Color.blue(fog) / 255f
        )
        GLES20.glUniform1f(litShader.uFogNear, currentTrackSpec.fogNear)
        GLES20.glUniform1f(litShader.uFogFar, currentTrackSpec.fogFar)

        if (currentTrackSpec.isNight && player != null) {
            val fx = sin(player.headingRad)
            val fz = -cos(player.headingRad)
            GLES20.glUniform3f(litShader.uHeadlightPos, player.x + fx * 1.8f, player.y + 0.85f, player.z + fz * 1.8f)
            GLES20.glUniform3f(litShader.uHeadlightDir, fx, -0.09f, fz)
            GLES20.glUniform1f(litShader.uHeadlightStrength, 1.0f)
        } else {
            GLES20.glUniform3f(litShader.uHeadlightPos, 0f, 0f, 0f)
            GLES20.glUniform3f(litShader.uHeadlightDir, 0f, 0f, -1f)
            GLES20.glUniform1f(litShader.uHeadlightStrength, 0.0f)
        }

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform1i(litShader.uTexture, 0)
    }

    private fun drawMeshWithTex(mesh: GlMesh, texId: Int) {
        if (mesh.vertexCount == 0) return
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        mesh.draw(litShader)
    }

    private fun drawCar(car: CarState) {
        val meshes = carMeshesMap[car.spec.id] ?: return

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, car.x, car.y, car.z)
        val yawDeg = -Math.toDegrees(car.headingRad.toDouble()).toFloat()
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(car.visualPitchRad.toDouble()).toFloat(), 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(car.visualRollRad.toDouble()).toFloat(), 0f, 0f, 1f)

        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(litShader.uModelMatrix, 1, false, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(litShader.uMvpMatrix, 1, false, mvpMatrix, 0)

        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures.whiteTex)
        GLES20.glUniform4f(litShader.uTintColor, 1f, 1f, 1f, 1f)
        meshes.bodyMesh.draw(litShader)

        // Taillights glow brighter when braking
        if (car.isBraking) {
            GLES20.glUniform4f(litShader.uTintColor, 1.5f, 0.15f, 0.12f, 1f)
        } else {
            GLES20.glUniform4f(litShader.uTintColor, 0.55f, 0.05f, 0.05f, 1f)
        }
        meshes.brakeLightsMesh.draw(litShader)

        // Headlights
        if (currentTrackSpec.isNight) {
            GLES20.glUniform4f(litShader.uTintColor, 1.5f, 1.45f, 1.15f, 1f)
        } else {
            GLES20.glUniform4f(litShader.uTintColor, 0.9f, 0.9f, 0.8f, 1f)
        }
        meshes.headlightsMesh.draw(litShader)

        // 4 Wheels
        GLES20.glUniform4f(litShader.uTintColor, 1f, 1f, 1f, 1f)
        val wheelPositions = arrayOf(
            floatArrayOf(-0.88f, 0.34f, -1.26f, 1f),
            floatArrayOf(0.88f, 0.34f, -1.26f, 1f),
            floatArrayOf(-0.88f, 0.34f, 1.24f, 0f),
            floatArrayOf(0.88f, 0.34f, 1.24f, 0f)
        )
        val spinDeg = -Math.toDegrees(car.wheelSpinAngle.toDouble()).toFloat()
        val steerDeg = -Math.toDegrees(car.wheelSteerAngle.toDouble()).toFloat()
        val wheelMat = FloatArray(16)

        for (wp in wheelPositions) {
            System.arraycopy(modelMatrix, 0, wheelMat, 0, 16)
            Matrix.translateM(wheelMat, 0, wp[0], wp[1], wp[2])
            if (wp[3] > 0.5f) {
                Matrix.rotateM(wheelMat, 0, steerDeg, 0f, 1f, 0f)
            }
            Matrix.rotateM(wheelMat, 0, spinDeg, 1f, 0f, 0f)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, wheelMat, 0)
            GLES20.glUniformMatrix4fv(litShader.uModelMatrix, 1, false, wheelMat, 0)
            GLES20.glUniformMatrix4fv(litShader.uMvpMatrix, 1, false, mvpMatrix, 0)
            meshes.wheelMesh.draw(litShader)
        }
    }

    private fun drawParticles() {
        val pMesh = particleMesh ?: return
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures.whiteTex)
        for (p in engine.particles) {
            if (!p.active) continue
            val lifeFrac = (p.life / p.maxLife).coerceIn(0f, 1f)
            val s = p.size * (0.5f + 0.5f * lifeFrac)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
            Matrix.scaleM(modelMatrix, 0, s, s, s)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
            GLES20.glUniformMatrix4fv(litShader.uModelMatrix, 1, false, modelMatrix, 0)
            GLES20.glUniformMatrix4fv(litShader.uMvpMatrix, 1, false, mvpMatrix, 0)
            GLES20.glUniform4f(
                litShader.uTintColor,
                Color.red(p.color) / 255f,
                Color.green(p.color) / 255f,
                Color.blue(p.color) / 255f,
                1f
            )
            pMesh.draw(litShader)
        }
    }
}
