package com.example.renderer

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.core.GraphicsPreset
import com.example.core.PitchConstants
import com.example.core.Vec3
import com.example.match.BallState
import com.example.match.PlayerActionState
import com.example.match.PlayerAgent
import com.example.model.KitDesign
import com.example.model.OffsideReplayLine
import com.example.model.PlayerPosition
import com.example.model.StadiumData
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

data class RenderSceneSnapshot(
    val ball: BallState = BallState(),
    val players: List<PlayerAgent> = emptyList(),
    val controlledPlayerId: String? = null,
    val homeKit: KitDesign = KitDesign(),
    val awayKit: KitDesign = KitDesign(0xFF0F172A, 0xFFF59E0B),
    val stadium: StadiumData = StadiumData(),
    val graphicsPreset: GraphicsPreset = GraphicsPreset.MEDIUM,
    val offsideLine: OffsideReplayLine = OffsideReplayLine(0f, 0f, false),
    val showOffsideLine: Boolean = true,
    val celebrationActive: Boolean = false,
    val stadiumPreviewMode: Boolean = false
)

/**
 * Hardware-accelerated OpenGL ES 2.0 3D renderer for the football stadium, pitch,
 * goals, 22 animated articulated players, rotating soccer ball, shadows, and crowd.
 *
 * Optimizations:
 * - Static geometry resident in GPU VBOs (cube, sphere, ring)
 * - Back-face culling enabled + GL_BLEND disabled for opaque geometry
 * - State-cached VBO binding and batched player shadow/body/head passes
 * - Batched stadium crowd strips instead of per-spectator draw calls
 * - Adaptive frame-time watchdog that trims secondary effects under GPU load
 */
class FootballGLRenderer(
    private val snapshotProvider: () -> RenderSceneSnapshot,
    private val onSimulationTick: (dt: Float) -> Unit = {}
) : GLSurfaceView.Renderer {

    private var programHandle = 0
    private var aPositionLoc = 0
    private var aNormalLoc = 0
    private var uMvpMatrixLoc = 0
    private var uColorLoc = 0
    private var uLightDirLoc = 0

    // Preallocated matrices
    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    // GPU VBO handles
    private var cubeVbo = 0
    private var sphereVbo = 0
    private var ringVbo = 0
    private var sphereVertexCount = 0
    private var ringVertexCount = 0

    // GL state cache (reset each frame)
    private var currentBoundVbo = 0
    private var blendEnabled = false

    private var camTargetX = 0f
    private var camTargetZ = 0f
    private var camAngleOrbit = 0f
    private var lastFrameNs = System.nanoTime()
    private var elapsedTimeSec = 0f
    private var viewportAspect = 1.6f

    // Adaptive quality watchdog
    private var avgFrameMs = 16.6f
    private var autoThrottleEffects = false

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.04f, 0.08f, 0.14f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        blendEnabled = false

        programHandle = createShaderProgram()
        aPositionLoc = GLES20.glGetAttribLocation(programHandle, "aPosition")
        aNormalLoc = GLES20.glGetAttribLocation(programHandle, "aNormal")
        uMvpMatrixLoc = GLES20.glGetUniformLocation(programHandle, "uMvpMatrix")
        uColorLoc = GLES20.glGetUniformLocation(programHandle, "uColor")
        uLightDirLoc = GLES20.glGetUniformLocation(programHandle, "uLightDir")

        val vboIds = IntArray(3)
        GLES20.glGenBuffers(3, vboIds, 0)
        cubeVbo = vboIds[0]
        sphereVbo = vboIds[1]
        ringVbo = vboIds[2]

        uploadBufferToVbo(cubeVbo, buildUnitCubeBuffer())
        uploadBufferToVbo(sphereVbo, buildSphereBuffer())
        uploadBufferToVbo(ringVbo, buildRingBuffer())

        currentBoundVbo = 0
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        viewportAspect = (width.toFloat() / height.coerceAtLeast(1)).coerceIn(0.45f, 2.5f)
        val fov = if (viewportAspect < 1f) 56f else 44f
        Matrix.perspectiveM(projMatrix, 0, fov, viewportAspect, 1.0f, 320f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val frameStartNs = System.nanoTime()
        val rawDt = ((frameStartNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNs = frameStartNs
        elapsedTimeSec += rawDt

        onSimulationTick(rawDt)
        val scene = snapshotProvider()

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(programHandle)
        GLES20.glEnableVertexAttribArray(aPositionLoc)
        GLES20.glEnableVertexAttribArray(aNormalLoc)
        currentBoundVbo = 0

        val floodBoost = (0.7f + scene.stadium.floodlightLevel * 0.08f).coerceAtMost(1.1f)
        GLES20.glUniform3f(uLightDirLoc, 0.35f, 0.88f, 0.32f)

        updateCamera(scene, rawDt)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        val renderShadows = scene.graphicsPreset.renderShadows && !autoThrottleEffects
        val renderTrail = scene.graphicsPreset.renderBallTrail && !autoThrottleEffects

        drawPitchAndLines(scene.stadium, floodBoost)
        drawStadium(scene.stadium, scene.graphicsPreset, scene.celebrationActive, floodBoost)
        drawGoals(floodBoost)

        if (scene.showOffsideLine && scene.offsideLine.active) {
            setBlending(true)
            drawBox(
                x = scene.offsideLine.lineX, y = 0.03f, z = 0f,
                sx = 0.28f, sy = 0.02f, sz = PitchConstants.HALF_WIDTH * 2f,
                yawRad = 0f, rollRad = 0f,
                r = 0.96f, g = 0.25f, b = 0.25f, a = 0.82f
            )
        }

        if (!scene.stadiumPreviewMode) {
            drawPlayersAndBallBatched(
                scene = scene,
                floodBoost = floodBoost,
                renderShadows = renderShadows,
                renderTrail = renderTrail
            )
        }

        val frameMs = (System.nanoTime() - frameStartNs) / 1_000_000f
        avgFrameMs = avgFrameMs * 0.92f + frameMs * 0.08f
        if (!autoThrottleEffects && avgFrameMs > 34f) {
            autoThrottleEffects = true
        } else if (autoThrottleEffects && avgFrameMs < 22f) {
            autoThrottleEffects = false
        }
    }

    private fun setBlending(enabled: Boolean) {
        if (blendEnabled == enabled) return
        blendEnabled = enabled
        if (enabled) {
            GLES20.glEnable(GLES20.GL_BLEND)
        } else {
            GLES20.glDisable(GLES20.GL_BLEND)
        }
    }

    private fun bindVbo(vboId: Int) {
        if (currentBoundVbo == vboId) return
        currentBoundVbo = vboId
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
        GLES20.glVertexAttribPointer(aPositionLoc, 3, GLES20.GL_FLOAT, false, 24, 0)
        GLES20.glVertexAttribPointer(aNormalLoc, 3, GLES20.GL_FLOAT, false, 24, 12)
    }

    private fun updateCamera(scene: RenderSceneSnapshot, dt: Float) {
        if (scene.stadiumPreviewMode) {
            camAngleOrbit += dt * 0.24f
            val dist = if (viewportAspect < 1f) 108f else 84f
            val eyeX = cos(camAngleOrbit) * dist
            val eyeZ = sin(camAngleOrbit) * dist
            Matrix.setLookAtM(viewMatrix, 0, eyeX, 42f, eyeZ, 0f, 3f, 0f, 0f, 1f, 0f)
            return
        }

        val targetBall = scene.ball.position
        val smooth = (dt * 4.8f).coerceIn(0f, 1f)
        camTargetX += (targetBall.x * 0.82f - camTargetX) * smooth
        camTargetZ += (targetBall.z * 0.58f - camTargetZ) * smooth

        val zoomOut = if (viewportAspect < 1f) 1.38f else 1.0f
        val celebZoom = if (scene.celebrationActive) 0.72f else 1.0f
        val camY = 26f * zoomOut * celebZoom
        val camZ = camTargetZ + 38f * zoomOut * celebZoom
        val camX = camTargetX - 6f

        Matrix.setLookAtM(
            viewMatrix, 0,
            camX, camY, camZ,
            camTargetX, 0.5f, camTargetZ,
            0f, 1f, 0f
        )
    }

    private fun drawPitchAndLines(stadium: StadiumData, floodBoost: Float) {
        setBlending(false)
        val turfQuality = stadium.pitchQualityLevel.coerceIn(1, 4)
        // Outer stadium apron
        drawBox(0f, -0.18f, 0f, 126f, 0.2f, 84f, 0f, 0f, 0.08f, 0.16f, 0.11f, 1f)

        // 16 alternating mowed grass strips
        val stripes = 16
        val stripeWidth = (PitchConstants.HALF_LENGTH * 2f) / stripes
        val contrast = 0.05f + turfQuality * 0.015f
        for (i in 0 until stripes) {
            val sx = -PitchConstants.HALF_LENGTH + stripeWidth * (i + 0.5f)
            val even = (i and 1) == 0
            val g = (if (even) 0.48f + contrast else 0.42f) * floodBoost
            val r = (if (even) 0.10f else 0.08f) * floodBoost
            val b = (if (even) 0.18f else 0.15f) * floodBoost
            drawBox(
                x = sx, y = -0.05f, z = 0f,
                sx = stripeWidth + 0.02f, sy = 0.1f, sz = PitchConstants.HALF_WIDTH * 2f,
                yawRad = 0f, rollRad = 0f,
                r = r.coerceAtMost(1f), g = g.coerceAtMost(1f), b = b.coerceAtMost(1f), a = 1f
            )
        }

        // Crisp white pitch lines (opaque for fast depth/no overdraw)
        val lw = 0.18f
        val yLine = 0.012f
        val hl = PitchConstants.HALF_LENGTH
        val hw = PitchConstants.HALF_WIDTH
        drawLineQuad(0f, yLine, hw, hl * 2f, lw)
        drawLineQuad(0f, yLine, -hw, hl * 2f, lw)
        drawLineQuad(hl, yLine, 0f, lw, hw * 2f)
        drawLineQuad(-hl, yLine, 0f, lw, hw * 2f)
        drawLineQuad(0f, yLine, 0f, lw, hw * 2f)
        drawBox(0f, yLine, 0f, 0.45f, 0.02f, 0.45f, 0f, 0f, 0.96f, 0.98f, 0.99f, 1f)

        var sign = -1f
        while (sign <= 1f) {
            val goalX = sign * hl
            val penEdgeX = sign * (hl - PitchConstants.PENALTY_AREA_LENGTH)
            val penCenterX = sign * (hl - PitchConstants.PENALTY_AREA_LENGTH * 0.5f)
            val phw = PitchConstants.PENALTY_AREA_HALF_WIDTH
            drawLineQuad(penEdgeX, yLine, 0f, lw, phw * 2f)
            drawLineQuad(penCenterX, yLine, phw, PitchConstants.PENALTY_AREA_LENGTH, lw)
            drawLineQuad(penCenterX, yLine, -phw, PitchConstants.PENALTY_AREA_LENGTH, lw)

            val gEdgeX = sign * (hl - PitchConstants.GOAL_AREA_LENGTH)
            val gCenterX = sign * (hl - PitchConstants.GOAL_AREA_LENGTH * 0.5f)
            val ghw = PitchConstants.GOAL_AREA_HALF_WIDTH
            drawLineQuad(gEdgeX, yLine, 0f, lw, ghw * 2f)
            drawLineQuad(gCenterX, yLine, ghw, PitchConstants.GOAL_AREA_LENGTH, lw)
            drawLineQuad(gCenterX, yLine, -ghw, PitchConstants.GOAL_AREA_LENGTH, lw)

            drawBox(sign * PitchConstants.PENALTY_SPOT_X, yLine, 0f, 0.35f, 0.02f, 0.35f, 0f, 0f, 0.96f, 0.98f, 0.99f, 1f)
            drawBox(goalX, 0.65f, -hw, 0.08f, 1.3f, 0.08f, 0f, 0f, 0.98f, 0.85f, 0.15f, 1f)
            drawBox(goalX, 0.65f, hw, 0.08f, 1.3f, 0.08f, 0f, 0f, 0.98f, 0.85f, 0.15f, 1f)
            sign += 2f
        }

        // Center circle ring (blended)
        setBlending(true)
        drawRing(0f, yLine + 0.005f, 0f, PitchConstants.CENTER_CIRCLE_RADIUS, 0.9f, 0.9f, 0.95f, 0.9f)
    }

    private fun drawGoals(floodBoost: Float) {
        val hl = PitchConstants.HALF_LENGTH
        val gw = PitchConstants.GOAL_HALF_WIDTH
        val gh = PitchConstants.GOAL_HEIGHT
        val gd = PitchConstants.GOAL_DEPTH
        val pr = 0.14f

        // Opaque posts & stanchions
        setBlending(false)
        var sign = -1f
        while (sign <= 1f) {
            val gx = sign * hl
            val backX = sign * (hl + gd)
            val midBackX = sign * (hl + gd * 0.5f)
            drawBox(gx, gh * 0.5f, -gw, pr, gh, pr, 0f, 0f, 0.96f, 0.97f, 0.99f, 1f)
            drawBox(gx, gh * 0.5f, gw, pr, gh, pr, 0f, 0f, 0.96f, 0.97f, 0.99f, 1f)
            drawBox(gx, gh, 0f, pr, pr, gw * 2f + pr, 0f, 0f, 0.96f, 0.97f, 0.99f, 1f)
            drawBox(backX, gh * 0.5f, -gw, 0.09f, gh, 0.09f, 0f, 0f, 0.8f, 0.84f, 0.9f, 1f)
            drawBox(backX, gh * 0.5f, gw, 0.09f, gh, 0.09f, 0f, 0f, 0.8f, 0.84f, 0.9f, 1f)
            drawBox(backX, gh, 0f, 0.09f, 0.09f, gw * 2f, 0f, 0f, 0.8f, 0.84f, 0.9f, 1f)
            drawBox(midBackX, gh, -gw, gd, 0.08f, 0.08f, 0f, 0f, 0.8f, 0.84f, 0.9f, 1f)
            drawBox(midBackX, gh, gw, gd, 0.08f, 0.08f, 0f, 0f, 0.8f, 0.84f, 0.9f, 1f)
            sign += 2f
        }

        // Translucent goal net panels
        setBlending(true)
        GLES20.glDepthMask(false)
        val na = 0.24f * floodBoost.coerceAtMost(1f)
        sign = -1f
        while (sign <= 1f) {
            val backX = sign * (hl + gd)
            val midBackX = sign * (hl + gd * 0.5f)
            drawBox(backX, gh * 0.5f, 0f, 0.04f, gh, gw * 2f, 0f, 0f, 0.88f, 0.93f, 0.98f, na)
            drawBox(midBackX, gh * 0.5f, -gw, gd, gh, 0.04f, 0f, 0f, 0.88f, 0.93f, 0.98f, na)
            drawBox(midBackX, gh * 0.5f, gw, gd, gh, 0.04f, 0f, 0f, 0.88f, 0.93f, 0.98f, na)
            drawBox(midBackX, gh, 0f, gd, 0.04f, gw * 2f, 0f, 0f, 0.88f, 0.93f, 0.98f, na)
            sign += 2f
        }
        GLES20.glDepthMask(true)
    }

    private fun drawStadium(
        stadium: StadiumData,
        preset: GraphicsPreset,
        celebrating: Boolean,
        floodBoost: Float
    ) {
        setBlending(false)
        val crowdBounce = if (celebrating) abs(sin(elapsedTimeSec * 9f)) * 0.45f else sin(elapsedTimeSec * 2.1f) * 0.08f
        val blocksPerTier = when (preset) {
            GraphicsPreset.LOW -> 2
            GraphicsPreset.MEDIUM -> 4
            GraphicsPreset.HIGH -> 6
        }

        drawStandTier(
            cx = 0f, cz = -42f, lengthX = 104f, depthZ = 9f,
            level = stadium.northStandLevel, alongX = true, zSign = -1f,
            crowdBlocks = blocksPerTier, bounce = crowdBounce, hasRoof = stadium.roofLevel >= 1
        )
        drawStandTier(
            cx = 0f, cz = 42f, lengthX = 104f, depthZ = 9f,
            level = stadium.southStandLevel, alongX = true, zSign = 1f,
            crowdBlocks = blocksPerTier, bounce = crowdBounce, hasRoof = stadium.roofLevel >= 2
        )
        drawStandTier(
            cx = 60f, cz = 0f, lengthX = 68f, depthZ = 9f,
            level = stadium.eastStandLevel, alongX = false, zSign = 1f,
            crowdBlocks = blocksPerTier, bounce = crowdBounce, hasRoof = stadium.roofLevel >= 2
        )
        drawStandTier(
            cx = -60f, cz = 0f, lengthX = 68f, depthZ = 9f,
            level = stadium.westStandLevel, alongX = false, zSign = -1f,
            crowdBlocks = blocksPerTier, bounce = crowdBounce, hasRoof = stadium.roofLevel >= 3
        )

        // 4 Corner Floodlight Towers
        val towerHeight = 16f + stadium.floodlightLevel * 4.5f
        val fb = floodBoost.coerceAtMost(1f)
        var sx = -1f
        while (sx <= 1f) {
            var sz = -1f
            while (sz <= 1f) {
                val tx = sx * 58f
                val tz = sz * 40f
                drawBox(tx, towerHeight * 0.5f, tz, 1.4f, towerHeight, 1.4f, 0f, 0f, 0.30f, 0.36f, 0.44f, 1f)
                drawBox(
                    tx * 0.96f, towerHeight + 0.8f, tz * 0.95f,
                    3.6f, 1.5f, 1.6f,
                    yawRad = if (tx > 0) 0.55f else -0.55f, rollRad = 0f,
                    r = 0.98f * fb, g = 0.96f, b = 0.85f, a = 1f
                )
                sz += 2f
            }
            sx += 2f
        }
    }

    private fun drawStandTier(
        cx: Float,
        cz: Float,
        lengthX: Float,
        depthZ: Float,
        level: Int,
        alongX: Boolean,
        zSign: Float,
        crowdBlocks: Int,
        bounce: Float,
        hasRoof: Boolean
    ) {
        val tiers = level.coerceIn(1, 5)
        val blockLen = (lengthX - 4f) / crowdBlocks
        for (t in 0 until tiers) {
            val h = 2.4f + t * 2.2f
            val offset = t * 2.6f * zSign
            val x = if (alongX) cx else cx + offset
            val z = if (alongX) cz + offset else cz
            val sx = if (alongX) lengthX else depthZ * 0.48f
            val sz = if (alongX) depthZ * 0.48f else lengthX
            val shade = 0.16f + t * 0.03f
            drawBox(x, h * 0.5f, z, sx, h, sz, 0f, 0f, shade, shade + 0.05f, shade + 0.12f, 1f)

            // Batched crowd strips along the tier (90%+ fewer draw calls than individual boxes)
            for (b in 0 until crowdBlocks) {
                val frac = (b + 0.5f) / crowdBlocks - 0.5f
                val px = if (alongX) x + frac * (lengthX - 4f) else x
                val pz = if (alongX) z else z + frac * (lengthX - 4f)
                val colorIdx = (b + t) % 3
                val cr = if (colorIdx == 0) 0.12f else if (colorIdx == 1) 0.95f else 0.92f
                val cg = if (colorIdx == 0) 0.78f else if (colorIdx == 1) 0.65f else 0.94f
                val cb = if (colorIdx == 0) 0.55f else if (colorIdx == 1) 0.18f else 0.98f
                val py = h + 0.42f + (((b and 1) * 0.5f) + 0.5f) * bounce
                val csx = if (alongX) blockLen * 0.92f else 1.4f
                val csz = if (alongX) 1.4f else blockLen * 0.92f
                drawBox(px, py, pz, csx, 0.82f, csz, 0f, 0f, cr, cg, cb, 1f)
            }
        }

        if (hasRoof) {
            val roofY = 3.6f + tiers * 2.3f
            val roofOffset = tiers * 1.4f * zSign
            val rx = if (alongX) cx else cx + roofOffset
            val rz = if (alongX) cz + roofOffset else cz
            val sx = if (alongX) lengthX + 4f else depthZ + 5f
            val sz = if (alongX) depthZ + 5f else lengthX + 4f
            drawBox(rx, roofY, rz, sx, 0.45f, sz, 0f, 0f, 0.22f, 0.28f, 0.36f, 1f)
        }
    }

    private fun drawPlayersAndBallBatched(
        scene: RenderSceneSnapshot,
        floodBoost: Float,
        renderShadows: Boolean,
        renderTrail: Boolean
    ) {
        val players = scene.players
        val ball = scene.ball
        val bp = ball.position

        // Pass 1: All blended ground rings & shadows (1 ring VBO bind total)
        setBlending(true)
        if (renderShadows) {
            for (i in players.indices) {
                val agent = players[i]
                if (agent.sentOff) continue
                drawRing(agent.position.x, 0.015f, agent.position.z, 0.46f, 0.03f, 0.06f, 0.04f, 0.35f)
            }
            val shadowRadius = (0.34f - bp.y * 0.025f).coerceIn(0.14f, 0.36f)
            drawRing(bp.x, 0.018f, bp.z, shadowRadius, 0.02f, 0.04f, 0.02f, 0.48f)
        }
        for (i in players.indices) {
            val agent = players[i]
            if (agent.sentOff) continue
            if (agent.id == scene.controlledPlayerId) {
                drawRing(agent.position.x, 0.025f, agent.position.z, 0.78f, 0.14f, 0.95f, 0.65f, 0.95f)
            } else if (agent.isHome) {
                drawRing(agent.position.x, 0.02f, agent.position.z, 0.62f, 0.35f, 0.85f, 0.98f, 0.35f)
            }
        }

        // Pass 2: All opaque player body boxes (legs, torso, arms — 1 cube VBO bind total)
        setBlending(false)
        val homeSecHex = scene.homeKit.secondaryColorHex
        val awaySecHex = scene.awayKit.secondaryColorHex
        val homePriHex = scene.homeKit.primaryColorHex
        val awayPriHex = scene.awayKit.primaryColorHex

        for (i in players.indices) {
            val agent = players[i]
            if (agent.sentOff) continue

            val isGk = agent.assignedPosition == PlayerPosition.GK
            val priHex = if (agent.isHome) homePriHex else awayPriHex
            val secHex = if (agent.isHome) homeSecHex else awaySecHex

            val jr: Float
            val jg: Float
            val jb: Float
            if (isGk) {
                if (agent.isHome) {
                    jr = 0.96f; jg = 0.72f; jb = 0.12f
                } else {
                    jr = 0.55f; jg = 0.24f; jb = 0.88f
                }
            } else {
                jr = ((priHex shr 16) and 0xFF) / 255f
                jg = ((priHex shr 8) and 0xFF) / 255f
                jb = (priHex and 0xFF) / 255f
            }
            val sr = (((secHex shr 16) and 0xFF) / 255f) * 0.85f
            val sg = (((secHex shr 8) and 0xFF) / 255f) * 0.85f
            val sb = ((secHex and 0xFF) / 255f) * 0.85f

            val px = agent.position.x
            val pz = agent.position.z

            val diveTilt = when (agent.actionState) {
                PlayerActionState.GK_DIVE -> 1.15f
                PlayerActionState.SLIDE_TACKLE -> 0.95f
                else -> 0f
            }
            val stride = if (agent.actionState == PlayerActionState.IDLE) 0f else sin(agent.animPhase) * 0.38f
            val bodyBob = if (agent.actionState == PlayerActionState.CELEBRATE) {
                abs(sin(agent.animPhase)) * 0.45f
            } else {
                abs(stride) * 0.12f
            }

            val yaw = agent.facingYaw
            val rightX = -sin(yaw)
            val rightZ = cos(yaw)
            val fwdX = cos(yaw)
            val fwdZ = sin(yaw)

            val legBaseY = if (diveTilt > 0.5f) 0.25f else 0.42f + bodyBob
            drawBox(
                px - rightX * 0.14f + fwdX * stride * 0.45f, legBaseY, pz - rightZ * 0.14f + fwdZ * stride * 0.45f,
                0.18f, 0.62f, 0.18f, yaw, diveTilt, sr, sg, sb, 1f
            )
            drawBox(
                px + rightX * 0.14f - fwdX * stride * 0.45f, legBaseY, pz + rightZ * 0.14f - fwdZ * stride * 0.45f,
                0.18f, 0.62f, 0.18f, yaw, diveTilt, sr, sg, sb, 1f
            )

            val torsoY = if (diveTilt > 0.5f) 0.42f else 1.04f + bodyBob
            drawBox(
                px, torsoY, pz,
                0.36f, 0.68f, 0.52f,
                yaw, diveTilt,
                (jr * floodBoost).coerceAtMost(1f),
                (jg * floodBoost).coerceAtMost(1f),
                (jb * floodBoost).coerceAtMost(1f),
                1f
            )

            val armRaise = if (agent.actionState == PlayerActionState.CELEBRATE) 0.42f else 0f
            drawBox(
                px - rightX * 0.34f - fwdX * stride * 0.3f, torsoY + armRaise, pz - rightZ * 0.34f - fwdZ * stride * 0.3f,
                0.14f, 0.52f, 0.14f, yaw, diveTilt, jr, jg, jb, 1f
            )
            drawBox(
                px + rightX * 0.34f + fwdX * stride * 0.3f, torsoY + armRaise, pz + rightZ * 0.34f + fwdZ * stride * 0.3f,
                0.14f, 0.52f, 0.14f, yaw, diveTilt, jr, jg, jb, 1f
            )
        }

        // Pass 3: All opaque player heads + soccer ball sphere (1 sphere VBO bind total)
        for (i in players.indices) {
            val agent = players[i]
            if (agent.sentOff) continue
            val diveTilt = when (agent.actionState) {
                PlayerActionState.GK_DIVE -> 1.15f
                PlayerActionState.SLIDE_TACKLE -> 0.95f
                else -> 0f
            }
            val stride = if (agent.actionState == PlayerActionState.IDLE) 0f else sin(agent.animPhase) * 0.38f
            val bodyBob = if (agent.actionState == PlayerActionState.CELEBRATE) {
                abs(sin(agent.animPhase)) * 0.45f
            } else {
                abs(stride) * 0.12f
            }
            val headY = if (diveTilt > 0.5f) 0.55f else 1.56f + bodyBob
            drawSphere(agent.position.x, headY, agent.position.z, 0.21f, 0f, 0.88f, 0.72f, 0.58f, 1f)
        }

        val fb = floodBoost.coerceAtMost(1f)
        drawSphere(bp.x, bp.y, bp.z, PitchConstants.BALL_RADIUS * 1.45f, ball.spinPitchAngle, 0.97f * fb, 0.97f * fb, 0.95f * fb, 1f)

        // Pass 4: Ball dark pentagon accent & optional shot trail
        setBlending(true)
        drawBox(bp.x, bp.y, bp.z, 0.18f, 0.18f, 0.18f, ball.spinYawAngle, ball.spinPitchAngle, 0.12f, 0.14f, 0.18f, 0.75f)
        if (renderTrail && ball.trail.size > 2) {
            val n = ball.trail.size
            for (i in 0 until n) {
                val tp = ball.trail[i]
                val alpha = (i + 1).toFloat() / n * 0.42f
                val size = 0.08f + (i.toFloat() / n) * 0.09f
                drawSphere(tp.x, tp.y, tp.z, size, 0f, 0.98f, 0.82f, 0.25f, alpha)
            }
        }
    }

    private fun drawLineQuad(x: Float, y: Float, z: Float, sx: Float, sz: Float) {
        drawBox(x, y, z, sx, 0.015f, sz, 0f, 0f, 0.96f, 0.98f, 0.99f, 1f)
    }

    private fun drawBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        yawRad: Float, rollRad: Float,
        r: Float, g: Float, b: Float, a: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (yawRad != 0f) {
            Matrix.rotateM(modelMatrix, 0, (-yawRad * 180f / PI.toFloat()), 0f, 1f, 0f)
        }
        if (rollRad != 0f) {
            Matrix.rotateM(modelMatrix, 0, (rollRad * 180f / PI.toFloat()), 0f, 0f, 1f)
        }
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(uMvpMatrixLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniform4f(uColorLoc, r, g, b, a)
        bindVbo(cubeVbo)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
    }

    private fun drawSphere(
        x: Float, y: Float, z: Float,
        radius: Float, rotRad: Float,
        r: Float, g: Float, b: Float, a: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (rotRad != 0f) {
            Matrix.rotateM(modelMatrix, 0, (rotRad * 180f / PI.toFloat()), 0f, 0f, 1f)
        }
        Matrix.scaleM(modelMatrix, 0, radius, radius, radius)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(uMvpMatrixLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniform4f(uColorLoc, r, g, b, a)
        bindVbo(sphereVbo)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, sphereVertexCount)
    }

    private fun drawRing(
        x: Float, y: Float, z: Float,
        outerRadius: Float,
        r: Float, g: Float, b: Float, a: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.scaleM(modelMatrix, 0, outerRadius, 1f, outerRadius)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(uMvpMatrixLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniform4f(uColorLoc, r, g, b, a)
        bindVbo(ringVbo)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, ringVertexCount)
    }

    private fun uploadBufferToVbo(vboId: Int, buffer: FloatBuffer) {
        buffer.position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
        GLES20.glBufferData(
            GLES20.GL_ARRAY_BUFFER,
            buffer.capacity() * 4,
            buffer,
            GLES20.GL_STATIC_DRAW
        )
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun buildUnitCubeBuffer(): FloatBuffer {
        val v = floatArrayOf(
            // Front (+Z)
            -0.5f, -0.5f, 0.5f, 0f, 0f, 1f, 0.5f, -0.5f, 0.5f, 0f, 0f, 1f, 0.5f, 0.5f, 0.5f, 0f, 0f, 1f,
            -0.5f, -0.5f, 0.5f, 0f, 0f, 1f, 0.5f, 0.5f, 0.5f, 0f, 0f, 1f, -0.5f, 0.5f, 0.5f, 0f, 0f, 1f,
            // Back (-Z)
            0.5f, -0.5f, -0.5f, 0f, 0f, -1f, -0.5f, -0.5f, -0.5f, 0f, 0f, -1f, -0.5f, 0.5f, -0.5f, 0f, 0f, -1f,
            0.5f, -0.5f, -0.5f, 0f, 0f, -1f, -0.5f, 0.5f, -0.5f, 0f, 0f, -1f, 0.5f, 0.5f, -0.5f, 0f, 0f, -1f,
            // Top (+Y)
            -0.5f, 0.5f, 0.5f, 0f, 1f, 0f, 0.5f, 0.5f, 0.5f, 0f, 1f, 0f, 0.5f, 0.5f, -0.5f, 0f, 1f, 0f,
            -0.5f, 0.5f, 0.5f, 0f, 1f, 0f, 0.5f, 0.5f, -0.5f, 0f, 1f, 0f, -0.5f, 0.5f, -0.5f, 0f, 1f, 0f,
            // Bottom (-Y)
            -0.5f, -0.5f, -0.5f, 0f, -1f, 0f, 0.5f, -0.5f, -0.5f, 0f, -1f, 0f, 0.5f, -0.5f, 0.5f, 0f, -1f, 0f,
            -0.5f, -0.5f, -0.5f, 0f, -1f, 0f, 0.5f, -0.5f, 0.5f, 0f, -1f, 0f, -0.5f, -0.5f, 0.5f, 0f, -1f, 0f,
            // Right (+X)
            0.5f, -0.5f, 0.5f, 1f, 0f, 0f, 0.5f, -0.5f, -0.5f, 1f, 0f, 0f, 0.5f, 0.5f, -0.5f, 1f, 0f, 0f,
            0.5f, -0.5f, 0.5f, 1f, 0f, 0f, 0.5f, 0.5f, -0.5f, 1f, 0f, 0f, 0.5f, 0.5f, 0.5f, 1f, 0f, 0f,
            // Left (-X)
            -0.5f, -0.5f, -0.5f, -1f, 0f, 0f, -0.5f, -0.5f, 0.5f, -1f, 0f, 0f, -0.5f, 0.5f, 0.5f, -1f, 0f, 0f,
            -0.5f, -0.5f, -0.5f, -1f, 0f, 0f, -0.5f, 0.5f, 0.5f, -1f, 0f, 0f, -0.5f, 0.5f, -0.5f, -1f, 0f, 0f
        )
        return ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(v)
            position(0)
        }
    }

    private fun buildSphereBuffer(): FloatBuffer {
        val stacks = 7
        val slices = 10
        val data = ArrayList<Float>(stacks * slices * 36)
        for (i in 0 until stacks) {
            val phi1 = (PI * i / stacks).toFloat()
            val phi2 = (PI * (i + 1) / stacks).toFloat()
            for (j in 0 until slices) {
                val th1 = (2.0 * PI * j / slices).toFloat()
                val th2 = (2.0 * PI * (j + 1) / slices).toFloat()
                val p1 = spherePt(phi1, th1)
                val p2 = spherePt(phi2, th1)
                val p3 = spherePt(phi2, th2)
                val p4 = spherePt(phi1, th2)
                // CCW outward winding for GL_CULL_FACE
                addVert(data, p1); addVert(data, p3); addVert(data, p2)
                addVert(data, p1); addVert(data, p4); addVert(data, p3)
            }
        }
        sphereVertexCount = data.size / 6
        return ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            for (f in data) put(f)
            position(0)
        }
    }

    private fun buildRingBuffer(): FloatBuffer {
        val segs = 24
        val inner = 0.86f
        val outer = 1.0f
        val data = ArrayList<Float>(segs * 36)
        for (i in 0 until segs) {
            val a1 = (2.0 * PI * i / segs).toFloat()
            val a2 = (2.0 * PI * (i + 1) / segs).toFloat()
            val i1 = Vec3(cos(a1) * inner, 0f, sin(a1) * inner)
            val o1 = Vec3(cos(a1) * outer, 0f, sin(a1) * outer)
            val o2 = Vec3(cos(a2) * outer, 0f, sin(a2) * outer)
            val i2 = Vec3(cos(a2) * inner, 0f, sin(a2) * inner)
            // CCW upward (+Y) winding for GL_CULL_FACE
            addVertUp(data, i1); addVertUp(data, o2); addVertUp(data, o1)
            addVertUp(data, i1); addVertUp(data, i2); addVertUp(data, o2)
        }
        ringVertexCount = data.size / 6
        return ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            for (f in data) put(f)
            position(0)
        }
    }

    private fun spherePt(phi: Float, theta: Float): Vec3 = Vec3(
        sin(phi) * cos(theta),
        cos(phi),
        sin(phi) * sin(theta)
    )

    private fun addVert(list: MutableList<Float>, p: Vec3) {
        list.add(p.x); list.add(p.y); list.add(p.z)
        list.add(p.x); list.add(p.y); list.add(p.z)
    }

    private fun addVertUp(list: MutableList<Float>, p: Vec3) {
        list.add(p.x); list.add(p.y); list.add(p.z)
        list.add(0f); list.add(1f); list.add(0f)
    }

    private fun createShaderProgram(): Int {
        val vsCode = """
            uniform mat4 uMvpMatrix;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            varying vec3 vNormal;
            void main() {
                vNormal = normalize(aNormal);
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
            }
        """.trimIndent()
        val fsCode = """
            precision mediump float;
            uniform vec4 uColor;
            uniform vec3 uLightDir;
            varying vec3 vNormal;
            void main() {
                float diff = max(dot(normalize(vNormal), normalize(uLightDir)), 0.0);
                float shade = 0.58 + diff * 0.42;
                gl_FragColor = vec4(uColor.rgb * shade, uColor.a);
            }
        """.trimIndent()

        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsCode)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsCode)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        return prog
    }

    private fun compileShader(type: Int, code: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, code)
        GLES20.glCompileShader(shader)
        return shader
    }
}
