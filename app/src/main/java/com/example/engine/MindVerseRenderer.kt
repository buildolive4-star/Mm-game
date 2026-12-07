package com.example.engine

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.audio.SoundEffectsManager
import com.example.data.GraphicsQuality
import com.example.data.HudSnapshot
import com.example.data.InteractablePrompt
import com.example.data.InteractableType
import com.example.data.PlayerProgressState
import com.example.engine.glb.GlbAssetId
import com.example.engine.glb.GpuMaterial
import com.example.engine.glb.GpuModel
import com.example.engine.glb.GpuUploader
import com.example.engine.glb.LoadedGlbData
import com.example.engine.glb.SkeletonEvaluator
import com.example.engine.math.CircleCollider
import com.example.engine.math.Math3D
import com.example.engine.shaders.ShaderLibrary
import com.example.engine.world.TerrainAndPropsBuilder
import com.example.engine.world.VillageWorldData
import com.example.engine.world.WorldBuiltProps
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

class MindVerseRenderer(
    private val soundEffects: SoundEffectsManager,
    private val onHudUpdate: (HudSnapshot) -> Unit
) : GLSurfaceView.Renderer {

    @Volatile
    var quality: GraphicsQuality = GraphicsQuality.MEDIUM

    @Volatile
    var progressState: PlayerProgressState = PlayerProgressState()

    @Volatile
    var isSimulationPaused: Boolean = false

    @Volatile
    private var pendingAssets: Map<GlbAssetId, LoadedGlbData>? = null

    private var shaders: ShaderLibrary? = null
    private var worldProps: WorldBuiltProps? = null
    private val models = HashMap<GlbAssetId, GpuModel>()

    private var heroEvaluator: SkeletonEvaluator? = null
    private var cowEvaluator: SkeletonEvaluator? = null
    private var cartEvaluator: SkeletonEvaluator? = null
    private var grazingCowEvaluator: SkeletonEvaluator? = null

    // Matrices (pre-allocated for zero GC in render loop)
    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val identityMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val collisionOut = FloatArray(2)

    // Player state
    private var playerX = 0f
    private var playerY = 0.2f
    private var playerZ = 50f
    private var playerVelX = 0f
    private var playerVelY = 0f
    private var playerVelZ = 0f
    private var playerYawRad = PI.toFloat() // Facing North (-Z)
    private var isGrounded = true
    private var jumpQueued = false

    // Input state
    @Volatile
    private var joyX = 0f
    @Volatile
    private var joyY = 0f
    @Volatile
    private var cameraOrbitOffsetYaw = 0f
    @Volatile
    private var cameraPitchRad = 0.34f
    @Volatile
    private var lastOrbitDragTimeSec = -10f
    private var cameraFollowYaw = PI.toFloat()

    // Moving Cow + Hitched Hand Cart state
    private var cowWaypointIdx = 0
    private var cowX = -14f
    private var cowZ = 28f
    private var cowYawRad = (PI * 0.5).toFloat()
    private var cowAnimTime = 0f

    // Bell animation
    private var bellSwingTimer = 0f

    // Timing & HUD throttling
    private var lastFrameNs = 0L
    private var totalTimeSec = 0f
    private var lastHudEmitMs = 0L
    private var frameCounter = 0
    private var fpsTimerMs = 0L
    private var currentFps = 60

    private val sunDir = floatArrayOf(0.45f, 0.78f, 0.42f)
    private var viewportWidth = 1080
    private var viewportHeight = 1920

    fun setLoadedAssets(assets: Map<GlbAssetId, LoadedGlbData>, initialProgress: PlayerProgressState) {
        pendingAssets = assets
        progressState = initialProgress
        playerX = initialProgress.savedX.coerceIn(-68f, 68f)
        playerZ = initialProgress.savedZ.coerceIn(-68f, 68f)
        playerY = TerrainAndPropsBuilder.terrainHeight(playerX, playerZ)
    }

    fun setJoystickInput(x: Float, y: Float) {
        joyX = x
        joyY = y
    }

    fun onCameraDrag(deltaXNorm: Float, deltaYNorm: Float) {
        cameraOrbitOffsetYaw -= deltaXNorm * 2.6f
        cameraPitchRad = Math3D.clamp(cameraPitchRad + deltaYNorm * 1.4f, 0.14f, 0.78f)
        lastOrbitDragTimeSec = totalTimeSec
    }

    fun triggerJump() {
        jumpQueued = true
    }

    fun triggerBellRing() {
        bellSwingTimer = 3.5f
    }

    fun resetTimingOnResume() {
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.03f, 0.06f, 0.14f, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        shaders = ShaderLibrary()
        worldProps = TerrainAndPropsBuilder.buildAll()
        uploadPendingOrFallbacks()
        lastFrameNs = System.nanoTime()
        fpsTimerMs = System.currentTimeMillis()
    }

    private fun uploadPendingOrFallbacks() {
        val loaded = pendingAssets
        pendingAssets = null

        models.values.forEach { GpuUploader.deleteModel(it) }
        models.clear()

        for (assetId in GlbAssetId.entries) {
            val data = loaded?.get(assetId)
            val gpuModel = if (data != null && data.meshes.isNotEmpty()) {
                GpuUploader.uploadGlbModel(data)
            } else {
                data?.freeCpuCaches()
                GpuUploader.buildFallbackModel(assetId)
            }
            models[assetId] = gpuModel
        }

        models[GlbAssetId.HERO_ARYAVEER]?.let { heroEvaluator = SkeletonEvaluator(it) }
        models[GlbAssetId.VILLAGE_COW]?.let {
            cowEvaluator = SkeletonEvaluator(it)
            grazingCowEvaluator = SkeletonEvaluator(it)
        }
        models[GlbAssetId.HAND_CART]?.let { cartEvaluator = SkeletonEvaluator(it) }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = max(1, width)
        viewportHeight = max(1, height)
        GLES30.glViewport(0, 0, viewportWidth, viewportHeight)
        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        val fov = if (aspect < 1f) 56f else 48f
        Matrix.perspectiveM(projMatrix, 0, fov, aspect, 0.25f, 340f)
        updateCamera(0f)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (pendingAssets != null) {
            uploadPendingOrFallbacks()
        }

        val nowNs = System.nanoTime()
        val rawDt = if (lastFrameNs == 0L) 0.016f else (nowNs - lastFrameNs) / 1_000_000_000f
        lastFrameNs = nowNs
        val dt = if (isSimulationPaused) 0f else rawDt.coerceIn(0.001f, 0.045f)

        if (!isSimulationPaused) {
            totalTimeSec += dt
            updatePhysics(dt)
            updateCowLoop(dt)
            if (bellSwingTimer > 0f) bellSwingTimer = max(0f, bellSwingTimer - dt)
        }
        updateCamera(dt)

        renderScene()
        emitHudIfReady()
    }

    private fun updatePhysics(dt: Float) {
        val inputLen = sqrt(joyX * joyX + joyY * joyY)
        val camForwardYaw = cameraFollowYaw + cameraOrbitOffsetYaw

        // Desired movement vector relative to camera
        val dirX: Float
        val dirZ: Float
        if (inputLen > 0.05f) {
            // joyY > 0 is forward (push up on screen), joyX > 0 is right
            val forwardX = sin(camForwardYaw)
            val forwardZ = cos(camForwardYaw)
            val rightX = -cos(camForwardYaw)
            val rightZ = sin(camForwardYaw)

            val wx = forwardX * joyY + rightX * joyX
            val wz = forwardZ * joyY + rightZ * joyX
            val wl = max(1e-4f, sqrt(wx * wx + wz * wz))
            dirX = wx / wl
            dirZ = wz / wl
        } else {
            dirX = 0f
            dirZ = 0f
        }

        val maxSpeed = 6.8f
        val moveScale = Math3D.clamp(inputLen, 0f, 1f)
        if (isGrounded) {
            val targetVx = dirX * maxSpeed * moveScale
            val targetVz = dirZ * maxSpeed * moveScale
            val accel = if (inputLen > 0.05f) 11f else 13f
            val blend = min(1f, accel * dt)
            playerVelX = Math3D.lerp(playerVelX, targetVx, blend)
            playerVelZ = Math3D.lerp(playerVelZ, targetVz, blend)

            if (inputLen > 0.08f) {
                val targetYaw = atan2(dirX, dirZ)
                playerYawRad = Math3D.lerpAngle(playerYawRad, targetYaw, min(1f, 10f * dt))
            }
        } else {
            // Subtle air control while preserving forward leap momentum
            if (inputLen > 0.08f) {
                playerVelX = Math3D.lerp(playerVelX, dirX * maxSpeed, 1.8f * dt)
                playerVelZ = Math3D.lerp(playerVelZ, dirZ * maxSpeed, 1.8f * dt)
            }
        }

        // Forward-momentum Jump Physics!
        if (jumpQueued && isGrounded) {
            jumpQueued = false
            isGrounded = false
            playerVelY = 7.4f
            val currentHorizSpeed = sqrt(playerVelX * playerVelX + playerVelZ * playerVelZ)
            if (currentHorizSpeed < 3.6f) {
                // Even from a standstill, launch cleanly forward into a leap!
                val fx = sin(playerYawRad)
                val fz = cos(playerYawRad)
                playerVelX = fx * 4.8f
                playerVelZ = fz * 4.8f
            } else {
                // Boost existing run momentum slightly on takeoff
                playerVelX *= 1.14f
                playerVelZ *= 1.14f
            }
            soundEffects.playJump()
        } else {
            jumpQueued = false
        }

        // Gravity & integration
        playerVelY -= 19.6f * dt
        playerX += playerVelX * dt
        playerZ += playerVelZ * dt
        playerY += playerVelY * dt

        // Collisions against village boundary & structures
        val maxBound = 70.5f
        val minZAllowed = if (progressState.isMission01Complete) -71.5f else -66.5f
        playerX = Math3D.clamp(playerX, -maxBound, maxBound)
        playerZ = Math3D.clamp(playerZ, minZAllowed, maxBound)

        val playerRadius = 0.52f
        for (box in VillageWorldData.aabbColliders) {
            if (Math3D.resolveAabbCircle(playerX, playerZ, playerRadius, box, collisionOut)) {
                playerX = collisionOut[0]
                playerZ = collisionOut[1]
            }
        }
        for (c in VillageWorldData.circleColliders) {
            if (Math3D.resolveCircleCollision(playerX, playerZ, playerRadius, c, collisionOut)) {
                playerX = collisionOut[0]
                playerZ = collisionOut[1]
            }
        }
        // Moving Cow + Hand Cart colliders
        val movingCowCol = CircleCollider(cowX, cowZ, 1.15f)
        if (Math3D.resolveCircleCollision(playerX, playerZ, playerRadius, movingCowCol, collisionOut)) {
            playerX = collisionOut[0]
            playerZ = collisionOut[1]
        }
        val cartX = cowX - sin(cowYawRad) * 2.25f
        val cartZ = cowZ - cos(cowYawRad) * 2.25f
        val cartCol = CircleCollider(cartX, cartZ, 1.1f)
        if (Math3D.resolveCircleCollision(playerX, playerZ, playerRadius, cartCol, collisionOut)) {
            playerX = collisionOut[0]
            playerZ = collisionOut[1]
        }

        // Ground height
        val groundY = max(-0.18f, TerrainAndPropsBuilder.terrainHeight(playerX, playerZ))
        if (playerY <= groundY) {
            playerY = groundY
            playerVelY = 0f
            isGrounded = true
        }

        // Footsteps SFX
        val horizSpeed = sqrt(playerVelX * playerVelX + playerVelZ * playerVelZ)
        if (isGrounded && horizSpeed > 1.1f) {
            val onSandstone = kotlin.math.abs(playerX) < 3.6f || sqrt(playerX * playerX + playerZ * playerZ) < 11.5f
            soundEffects.playFootstep(onSandstone, horizSpeed / maxSpeed)
        }

        // Procedural Mixamo bone animation
        heroEvaluator?.evaluateMixamoProcedural(totalTimeSec, horizSpeed, isGrounded, playerVelY)
    }

    private fun updateCowLoop(dt: Float) {
        val waypoints = VillageWorldData.cowLoopWaypoints
        val target = waypoints[cowWaypointIdx]
        val dx = target.first - cowX
        val dz = target.second - cowZ
        val dist = sqrt(dx * dx + dz * dz)
        if (dist < 1.2f) {
            cowWaypointIdx = (cowWaypointIdx + 1) % waypoints.size
        } else {
            val dirX = dx / dist
            val dirZ = dz / dist
            // Polite slowdown when Aryaveer blocks the road ahead of the cow
            val px = playerX - cowX
            val pz = playerZ - cowZ
            val pDist = sqrt(px * px + pz * pz)
            val aheadDot = if (pDist > 0.01f) (px * dirX + pz * dirZ) / pDist else 0f
            val politeFactor = if (pDist < 3.8f && aheadDot > 0.25f) 0.14f else 1.0f

            val moveSpeed = 1.75f * politeFactor
            cowX += dirX * moveSpeed * dt
            cowZ += dirZ * moveSpeed * dt
            val targetYaw = atan2(dirX, dirZ)
            cowYawRad = Math3D.lerpAngle(cowYawRad, targetYaw, min(1f, 3.2f * dt))
            cowAnimTime += dt * politeFactor
        }

        val cowDistToPlayer = sqrt((cowX - playerX) * (cowX - playerX) + (cowZ - playerZ) * (cowZ - playerZ))
        if (cowDistToPlayer <= quality.animPauseDistanceMeters) {
            val cowModel = models[GlbAssetId.VILLAGE_COW]
            val cowClip = cowModel?.animations?.firstOrNull { it.name.contains("Animation", ignoreCase = true) }
                ?: cowModel?.animations?.firstOrNull()
            cowEvaluator?.evaluateGltfClip(cowClip, cowAnimTime)

            val cartModel = models[GlbAssetId.HAND_CART]
            val cartClip = cartModel?.animations?.firstOrNull { it.name.contains("Cart_Pull", ignoreCase = true) }
                ?: cartModel?.animations?.firstOrNull()
            cartEvaluator?.evaluateGltfClip(cartClip, cowAnimTime)
        }
    }

    private fun updateCamera(dt: Float) {
        // Gentle auto-follow behind Aryaveer (no whipping/snapping)
        val followLerp = 1f - exp(-2.1f * dt)
        cameraFollowYaw = Math3D.lerpAngle(cameraFollowYaw, playerYawRad, followLerp)

        // 2-second grace delay after right-side touch-drag before slowly centering behind character
        if (totalTimeSec - lastOrbitDragTimeSec >= 2.0f) {
            val recenterLerp = 1f - exp(-1.15f * dt)
            cameraOrbitOffsetYaw = Math3D.lerp(cameraOrbitOffsetYaw, 0f, recenterLerp)
        }

        val effectiveCamYaw = cameraFollowYaw + cameraOrbitOffsetYaw
        val camDist = 6.2f
        val horizDist = camDist * cos(cameraPitchRad)
        val camHeight = 1.65f + camDist * sin(cameraPitchRad)

        val eyeX = playerX - sin(effectiveCamYaw) * horizDist
        val eyeZ = playerZ - cos(effectiveCamYaw) * horizDist
        val groundAtCam = TerrainAndPropsBuilder.terrainHeight(eyeX, eyeZ)
        val eyeY = max(groundAtCam + 0.9f, playerY + camHeight)

        Math3D.setLookAt(viewMatrix, eyeX, eyeY, eyeZ, playerX, playerY + 1.25f, playerZ)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
    }

    private fun renderScene() {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        val s = shaders ?: return
        val props = worldProps ?: return

        val camYaw = cameraFollowYaw + cameraOrbitOffsetYaw
        val camDist = 6.2f
        val camX = playerX - sin(camYaw) * camDist * cos(cameraPitchRad)
        val camZ = playerZ - cos(camYaw) * camDist * cos(cameraPitchRad)
        val camY = max(TerrainAndPropsBuilder.terrainHeight(camX, camZ) + 0.9f, playerY + 1.65f + camDist * sin(cameraPitchRad))

        // 1. Sky Dome
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(s.skyProgram)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, camX, camY, camZ)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(s.skyProgram, "uMvp"), 1, false, mvpMatrix, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(s.skyProgram, "uSunDir"), 1, sunDir, 0)
        drawSimpleMesh(props.skyDomeMesh)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_CULL_FACE)

        // 2. Multi-Biome Procedural Terrain ("Jameen")
        GLES30.glUseProgram(s.terrainProgram)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(s.terrainProgram, "uMvp"), 1, false, vpMatrix, 0)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(s.terrainProgram, "uCameraPos"), camX, camY, camZ)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(s.terrainProgram, "uSunDir"), 1, sunDir, 0)
        drawSimpleMesh(props.terrainMesh)

        // 3. Opaque World Shader setup
        GLES30.glUseProgram(s.worldProgram)
        val uMvp = GLES30.glGetUniformLocation(s.worldProgram, "uMvp")
        val uModel = GLES30.glGetUniformLocation(s.worldProgram, "uModel")
        val uUseSkin = GLES30.glGetUniformLocation(s.worldProgram, "uUseSkinning")
        val uJoints = GLES30.glGetUniformLocation(s.worldProgram, "uJointMatrices")
        val uTime = GLES30.glGetUniformLocation(s.worldProgram, "uTime")
        val uWind = GLES30.glGetUniformLocation(s.worldProgram, "uWindStrength")
        val uModelH = GLES30.glGetUniformLocation(s.worldProgram, "uModelHeight")
        val uBaseCol = GLES30.glGetUniformLocation(s.worldProgram, "uBaseColor")
        val uMetallic = GLES30.glGetUniformLocation(s.worldProgram, "uMetallic")
        val uRough = GLES30.glGetUniformLocation(s.worldProgram, "uRoughness")
        val uHasTex = GLES30.glGetUniformLocation(s.worldProgram, "uHasTexture")
        val uTex = GLES30.glGetUniformLocation(s.worldProgram, "uTexture")
        val uAlphaCut = GLES30.glGetUniformLocation(s.worldProgram, "uAlphaCutoff")
        val uCamPos = GLES30.glGetUniformLocation(s.worldProgram, "uCameraPos")
        val uSun = GLES30.glGetUniformLocation(s.worldProgram, "uSunDir")
        val uEmissive = GLES30.glGetUniformLocation(s.worldProgram, "uEmissiveBoost")

        GLES30.glUniform1f(uTime, totalTimeSec)
        GLES30.glUniform3f(uCamPos, camX, camY, camZ)
        GLES30.glUniform3fv(uSun, 1, sunDir, 0)
        GLES30.glUniform1i(uTex, 0)

        val drawDistSq = quality.drawDistanceMeters * quality.drawDistanceMeters
        val animDistSq = quality.animPauseDistanceMeters * quality.animPauseDistanceMeters

        fun drawGpuModel(
            model: GpuModel,
            wx: Float, wy: Float, wz: Float,
            yawDeg: Float,
            extraScale: Float,
            evaluator: SkeletonEvaluator? = null,
            emissive: Float = 0f,
            extraPitchDeg: Float = 0f
        ) {
            val totalScale = model.autoScaleToGround * extraScale
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, wx, wy + model.groundOffsetY * extraScale, wz)
            if (yawDeg != 0f) Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
            if (extraPitchDeg != 0f) Matrix.rotateM(modelMatrix, 0, extraPitchDeg, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, totalScale, totalScale, totalScale)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

            GLES30.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
            GLES30.glUniformMatrix4fv(uModel, 1, false, modelMatrix, 0)
            GLES30.glUniform1f(uModelH, max(0.5f, model.boundsMax[1] - model.boundsMin[1]))
            GLES30.glUniform1f(uEmissive, emissive)

            val distSq = (wx - playerX) * (wx - playerX) + (wz - playerZ) * (wz - playerZ)
            val wind = if (distSq <= animDistSq) model.windSwayAmount else 0f
            GLES30.glUniform1f(uWind, wind)

            if (model.isSkinned && evaluator != null) {
                GLES30.glUniformMatrix4fv(uJoints, 54, false, evaluator.jointMatrices, 0)
            }

            for (mesh in model.meshes) {
                GLES30.glUniform1i(uUseSkin, if (mesh.isSkinned && evaluator != null) 1 else 0)
                val mat = model.materials.getOrNull(mesh.materialIndex)
                    ?: model.materials.firstOrNull()
                    ?: DEFAULT_GPU_MATERIAL
                if (mat.doubleSided) GLES30.glDisable(GLES30.GL_CULL_FACE) else GLES30.glEnable(GLES30.GL_CULL_FACE)
                GLES30.glUniform4fv(uBaseCol, 1, mat.baseColor, 0)
                GLES30.glUniform1f(uMetallic, mat.metallic)
                GLES30.glUniform1f(uRough, mat.roughness)
                GLES30.glUniform1f(uAlphaCut, mat.alphaCutoff)

                if (mat.textureId > 0) {
                    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, mat.textureId)
                    GLES30.glUniform1i(uHasTex, 1)
                } else {
                    GLES30.glUniform1i(uHasTex, 0)
                }

                // Node-animated non-skinned sub-mesh transform
                if (!model.isSkinned && evaluator != null && mesh.nodeIndex in evaluator.worldMatrices.indices) {
                    val subModel = FloatArray(16)
                    val subMvp = FloatArray(16)
                    Matrix.multiplyMM(subModel, 0, modelMatrix, 0, evaluator.worldMatrices[mesh.nodeIndex], 0)
                    Matrix.multiplyMM(subMvp, 0, vpMatrix, 0, subModel, 0)
                    GLES30.glUniformMatrix4fv(uModel, 1, false, subModel, 0)
                    GLES30.glUniformMatrix4fv(uMvp, 1, false, subMvp, 0)
                }

                drawWorldMesh(mesh.vboId, mesh.iboId, mesh.indexCount, mesh.useIntIndices, mesh.isSkinned)
            }
            GLES30.glEnable(GLES30.GL_CULL_FACE)
        }

        // Draw Hero Aryaveer
        models[GlbAssetId.HERO_ARYAVEER]?.let { hero ->
            drawGpuModel(
                hero,
                playerX, playerY, playerZ,
                yawDeg = Math.toDegrees(playerYawRad.toDouble()).toFloat(),
                extraScale = 1f,
                evaluator = heroEvaluator
            )
        }

        // Draw Moving Cow + Hitched Hand Cart
        models[GlbAssetId.VILLAGE_COW]?.let { cow ->
            val cy = TerrainAndPropsBuilder.terrainHeight(cowX, cowZ)
            drawGpuModel(cow, cowX, cy, cowZ, Math.toDegrees(cowYawRad.toDouble()).toFloat(), 1f, cowEvaluator)
        }
        models[GlbAssetId.HAND_CART]?.let { cart ->
            val cartX = cowX - sin(cowYawRad) * 2.25f
            val cartZ = cowZ - cos(cowYawRad) * 2.25f
            val cy = TerrainAndPropsBuilder.terrainHeight(cartX, cartZ)
            drawGpuModel(cart, cartX, cy, cartZ, Math.toDegrees(cowYawRad.toDouble()).toFloat(), 1f, cartEvaluator)
        }

        // Draw Static & Animated GLB Placements with LOD Distance Culling
        var grassDrawn = 0
        val maxGrass = (42 * quality.grassDensityMultiplier).toInt()
        for (p in VillageWorldData.staticPlacements) {
            val dx = p.x - playerX
            val dz = p.z - playerZ
            val distSq = dx * dx + dz * dz
            if (distSq > drawDistSq) continue
            if (p.assetId == GlbAssetId.YARD_GRASS) {
                if (grassDrawn >= maxGrass) continue
                grassDrawn++
            }
            val mod = models[p.assetId] ?: continue
            val eval = if (p.assetId == GlbAssetId.VILLAGE_COW) {
                if (distSq <= animDistSq) {
                    val clip = mod.animations.firstOrNull()
                    grazingCowEvaluator?.evaluateGltfClip(clip, totalTimeSec * 0.65f)
                }
                grazingCowEvaluator
            } else null
            drawGpuModel(mod, p.x, p.y, p.z, p.yawDeg, p.uniformScaleMultiplier, eval)
        }

        // Draw Landmarks (Pedestal, Gates, Temple, Swinging Bell, Scroll, Lanterns, NPCs, Flowers, Pebbles)
        drawGpuModel(props.pedestalModel, 0f, 0.25f, 0f, totalTimeSec * 18f, 1f, emissive = 0.22f)
        drawGpuModel(props.gateArchModel, 0f, 0f, 58f, 0f, 1f) // South Gate
        drawGpuModel(props.gateArchModel, 0f, 0f, -68f, 0f, 1f) // North Exit Gate
        drawGpuModel(props.templeMandapaModel, 0f, 0f, -44f, 0f, 1f)

        // Swinging Temple Bell
        val bellPitch = if (bellSwingTimer > 0f) {
            sin(totalTimeSec * 11f) * 24f * (bellSwingTimer / 3.5f)
        } else {
            sin(totalTimeSec * 1.4f) * 2.5f
        }
        drawGpuModel(props.templeBellModel, 0f, 3.65f, -44f, 0f, 1f, extraPitchDeg = bellPitch)

        // Knowledge Scroll #01 inside Crystal Case at (24, -24)
        drawGpuModel(props.pedestalModel, 24f, 0f, -24f, 0f, 0.48f)
        if (!progressState.collectedScroll01) {
            val bob = sin(totalTimeSec * 2.6f) * 0.08f
            drawGpuModel(props.scrollModel, 24f, 1.32f + bob, -24f, totalTimeSec * 36f, 1f, emissive = 0.45f)
        }

        // Lantern Posts
        for ((lx, lz) in VillageWorldData.lanternPositions) {
            val distSq = (lx - playerX) * (lx - playerX) + (lz - playerZ) * (lz - playerZ)
            if (distSq <= drawDistSq) {
                drawGpuModel(props.lanternPostModel, lx, 0f, lz, 0f, 1f, emissive = 0.35f)
            }
        }

        // NPCs
        for (npc in VillageWorldData.npcs) {
            val model = when (npc.type) {
                InteractableType.NPC_RISHI_VEDANT -> props.npcRishiModel
                InteractableType.NPC_MAHARAJ_RUDRASEN -> props.npcKingModel
                InteractableType.NPC_CHANDRAPAL -> props.npcMerchantModel
                else -> props.npcGuardModel
            }
            drawGpuModel(model, npc.x, 0f, npc.z, npc.yawDeg, 1f)
        }

        // Aconitum Napellus Wildflowers & River Pebbles
        for ((fx, fz) in VillageWorldData.aconitumPositions) {
            if ((fx - playerX) * (fx - playerX) + (fz - playerZ) * (fz - playerZ) <= drawDistSq) {
                val fy = TerrainAndPropsBuilder.terrainHeight(fx, fz)
                drawGpuModel(props.aconitumClusterModel, fx, fy, fz, (fx * 17f) % 360f, 1f)
            }
        }
        for ((px, pz) in VillageWorldData.pebblePositions) {
            if ((px - playerX) * (px - playerX) + (pz - playerZ) * (pz - playerZ) <= drawDistSq) {
                val py = TerrainAndPropsBuilder.terrainHeight(px, pz)
                drawGpuModel(props.pebbleClusterModel, px, py, pz, (px * 29f) % 360f, 1f)
            }
        }

        // 4. Sacred Water Pond ("Kund") beside Ancient Temple
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glUseProgram(s.waterProgram)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(s.waterProgram, "uMvp"), 1, false, vpMatrix, 0)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(s.waterProgram, "uCameraPos"), camX, camY, camZ)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(s.waterProgram, "uSunDir"), 1, sunDir, 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(s.waterProgram, "uTime"), totalTimeSec)
        drawSimpleMesh(props.waterMesh)

        // 5. Ultra-Realistic PBR Optical Crystal Glass Shader (Relic Dome, Scroll Protective Case, Lantern Housings)
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(s.glassProgram)
        val gMvp = GLES30.glGetUniformLocation(s.glassProgram, "uMvp")
        val gModel = GLES30.glGetUniformLocation(s.glassProgram, "uModel")
        val gCam = GLES30.glGetUniformLocation(s.glassProgram, "uCameraPos")
        val gSun = GLES30.glGetUniformLocation(s.glassProgram, "uSunDir")
        val gTime = GLES30.glGetUniformLocation(s.glassProgram, "uTime")
        val gTint = GLES30.glGetUniformLocation(s.glassProgram, "uTintColor")

        GLES30.glUniform3f(gCam, camX, camY, camZ)
        GLES30.glUniform3fv(gSun, 1, sunDir, 0)
        GLES30.glUniform1f(gTime, totalTimeSec)

        fun drawCrystal(mesh: com.example.engine.glb.GpuMesh, x: Float, y: Float, z: Float, scale: Float, r: Float, g: Float, b: Float) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, x, y, z)
            Matrix.scaleM(modelMatrix, 0, scale, scale, scale)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
            GLES30.glUniformMatrix4fv(gMvp, 1, false, mvpMatrix, 0)
            GLES30.glUniformMatrix4fv(gModel, 1, false, modelMatrix, 0)
            GLES30.glUniform3f(gTint, r, g, b)
            drawSimpleMesh(mesh)
        }

        // Central Relic Optical Crystal Dome at (0, 0)
        drawCrystal(props.crystalDomeMesh, 0f, 0.72f, 0f, 1.0f, 0.60f, 0.90f, 1.0f)

        // Knowledge Scroll Protective Optical Crystal Case at (24, -24)
        drawCrystal(props.crystalCaseMesh, 24f, 1.18f, -24f, 1.0f, 0.75f, 0.88f, 1.0f)

        // Lantern Optical Crystal Housings
        for ((lx, lz) in VillageWorldData.lanternPositions) {
            if ((lx - playerX) * (lx - playerX) + (lz - playerZ) * (lz - playerZ) <= drawDistSq) {
                drawCrystal(props.crystalLanternGlassMesh, lx, 2.75f, lz, 1.0f, 1.0f, 0.88f, 0.62f)
            }
        }

        // Zone 02 Exit Gate Barrier Crystal Shield (when locked)
        if (!progressState.isMission01Complete) {
            drawCrystal(props.crystalCaseMesh, 0f, 2.6f, -68f, 3.6f, 0.95f, 0.35f, 0.25f)
        }

        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun drawSimpleMesh(mesh: com.example.engine.glb.GpuMesh) {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, mesh.vboId)
        val stride = 8 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 24)
        GLES30.glDisableVertexAttribArray(3)
        GLES30.glDisableVertexAttribArray(4)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, mesh.iboId)
        val type = if (mesh.useIntIndices) GLES30.GL_UNSIGNED_INT else GLES30.GL_UNSIGNED_SHORT
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, mesh.indexCount, type, 0)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun drawWorldMesh(vbo: Int, ibo: Int, count: Int, useInt: Boolean, isSkinned: Boolean) {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        val stride = if (isSkinned) 16 * 4 else 8 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 24)
        if (isSkinned) {
            GLES30.glEnableVertexAttribArray(3)
            GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, stride, 32)
            GLES30.glEnableVertexAttribArray(4)
            GLES30.glVertexAttribPointer(4, 4, GLES30.GL_FLOAT, false, stride, 48)
        } else {
            GLES30.glDisableVertexAttribArray(3)
            GLES30.glDisableVertexAttribArray(4)
        }

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
        val type = if (useInt) GLES30.GL_UNSIGNED_INT else GLES30.GL_UNSIGNED_SHORT
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, count, type, 0)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun emitHudIfReady() {
        frameCounter++
        val now = System.currentTimeMillis()
        if (now - fpsTimerMs >= 1000L) {
            currentFps = frameCounter
            frameCounter = 0
            fpsTimerMs = now
        }
        if (now - lastHudEmitMs < 66L) return
        lastHudEmitMs = now

        val interactable = findNearestInteractable()
        val enteredSquare = sqrt(playerX * playerX + playerZ * playerZ) < 11.5f
        val reachedAshram = sqrt((playerX + 28f) * (playerX + 28f) + (playerZ + 14f) * (playerZ + 14f)) < 11.0f
        val speed = sqrt(playerVelX * playerVelX + playerVelZ * playerVelZ)

        onHudUpdate(
            HudSnapshot(
                playerX = playerX,
                playerY = playerY,
                playerZ = playerZ,
                playerYawRad = playerYawRad,
                speedMps = speed,
                isGrounded = isGrounded,
                cowX = cowX,
                cowZ = cowZ,
                fps = currentFps,
                nearbyInteractable = interactable,
                enteredSquare = enteredSquare,
                reachedAshram = reachedAshram
            )
        )
    }

    private fun findNearestInteractable(): InteractablePrompt? {
        var bestDist = 4.6f
        var best: InteractablePrompt? = null

        for (npc in VillageWorldData.npcs) {
            val d = sqrt((playerX - npc.x) * (playerX - npc.x) + (playerZ - npc.z) * (playerZ - npc.z))
            if (d < bestDist) {
                bestDist = d
                best = InteractablePrompt(npc.type, npc.name, "TALK")
            }
        }

        if (!progressState.collectedScroll01) {
            val dScroll = sqrt((playerX - 24f) * (playerX - 24f) + (playerZ + 24f) * (playerZ + 24f))
            if (dScroll < bestDist) {
                bestDist = dScroll
                best = InteractablePrompt(InteractableType.KNOWLEDGE_SCROLL_01, "Knowledge Scroll #01", "COLLECT")
            }
        }

        val dBell = sqrt((playerX - 0f) * (playerX - 0f) + (playerZ + 44f) * (playerZ + 44f))
        if (dBell < 5.2f && dBell < bestDist) {
            bestDist = dBell
            best = InteractablePrompt(InteractableType.TEMPLE_BELL, "Ancient Temple Bell", "RING BELL")
        }

        val dGate = sqrt((playerX - 0f) * (playerX - 0f) + (playerZ + 68f) * (playerZ + 68f))
        if (dGate < 5.5f && dGate < bestDist) {
            best = InteractablePrompt(
                InteractableType.NORTH_EXIT_GATE,
                "Zone 02 Mystery Forest Gate",
                if (progressState.isMission01Complete) "ENTER ZONE 02" else "INSPECT GATE"
            )
        }

        return best
    }

    fun release() {
        shaders?.release()
        shaders = null
        models.values.forEach { GpuUploader.deleteModel(it) }
        models.clear()
        worldProps?.let { p ->
            val propSimple = intArrayOf(
                p.terrainMesh.vboId, p.terrainMesh.iboId,
                p.waterMesh.vboId, p.waterMesh.iboId,
                p.skyDomeMesh.vboId, p.skyDomeMesh.iboId,
                p.crystalDomeMesh.vboId, p.crystalDomeMesh.iboId,
                p.crystalCaseMesh.vboId, p.crystalCaseMesh.iboId,
                p.crystalLanternGlassMesh.vboId, p.crystalLanternGlassMesh.iboId
            )
            GLES30.glDeleteBuffers(propSimple.size, propSimple, 0)
            GpuUploader.deleteModel(p.pedestalModel)
            GpuUploader.deleteModel(p.gateArchModel)
            GpuUploader.deleteModel(p.templeMandapaModel)
            GpuUploader.deleteModel(p.templeBellModel)
            GpuUploader.deleteModel(p.scrollModel)
            GpuUploader.deleteModel(p.lanternPostModel)
            GpuUploader.deleteModel(p.aconitumClusterModel)
            GpuUploader.deleteModel(p.pebbleClusterModel)
            GpuUploader.deleteModel(p.npcRishiModel)
            GpuUploader.deleteModel(p.npcKingModel)
            GpuUploader.deleteModel(p.npcMerchantModel)
            GpuUploader.deleteModel(p.npcGuardModel)
        }
        worldProps = null
    }

    companion object {
        private val DEFAULT_GPU_MATERIAL = GpuMaterial(
            baseColor = floatArrayOf(0.8f, 0.8f, 0.8f, 1f),
            metallic = 0f,
            roughness = 0.6f,
            textureId = 0,
            doubleSided = false,
            alphaCutoff = 0f
        )
    }
}
