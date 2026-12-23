package com.example.afrina.core.avatar3d

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.afrina.core.avatar.AccessoryKind
import com.example.afrina.core.avatar.AvatarCustomizationState
import com.example.afrina.core.avatar.AvatarRepresentationKind
import com.example.afrina.core.avatar.EnvironmentSceneKind
import com.example.afrina.core.avatar.MakeupStylePreset
import com.example.afrina.core.model.AfrinaPersona
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

/**
 * Real-time OpenGL ES 2.0 3D Avatar Rendering Engine.
 * Supports:
 * - Articulated 3D meshes with real-time skeletal animation ([Procedural3DAvatarRigBuilder])
 * - Binary glTF 2.0 (.glb) loaded mesh rendering ([LoadedGlbModel])
 * - Blinn-Phong (Human) & Cel/Toon (Cartoon) GLSL fragment shaders
 * - GPU GLSL face blur & face pixelation privacy filters on face geometry
 * - Single-persona and multi-persona (NAFAS + AVA + RADIN) 3D stages
 * - Orbit camera rotation, zoom, and camera presets
 */
class Avatar3DGLRenderer : GLSurfaceView.Renderer {

    @Volatile
    private var primaryState: AvatarCustomizationState? = null

    @Volatile
    private var allPersonaStates: List<AvatarCustomizationState> = emptyList()

    @Volatile
    private var multiPersonaScene: Boolean = false

    @Volatile
    private var loadedGlbPreview: LoadedGlbModel? = null

    @Volatile
    private var inspectLoadedGlb: Boolean = false

    @Volatile
    private var orbitYawDeg: Float = 15f

    @Volatile
    private var orbitPitchDeg: Float = 10f

    @Volatile
    private var cameraDistance: Float = 3.1f

    @Volatile
    private var cameraTargetY: Float = 0.92f

    @Volatile
    private var viewportWidth: Int = 1

    @Volatile
    private var viewportHeight: Int = 1

    @Volatile
    private var pendingSnapshotCallback: ((Bitmap?) -> Unit)? = null

    @Volatile
    private var isSpeakingLive: Boolean = false

    @Volatile
    private var liveVoiceEnergy: Float = 0.8f

    @Volatile
    private var lastMouthOpenness: Float = 0f

    fun setSpeakingState(speaking: Boolean, energy: Float = 0.8f) {
        isSpeakingLive = speaking
        liveVoiceEnergy = energy.coerceIn(0.25f, 1.0f)
        if (!speaking) {
            lastMouthOpenness = 0f
        }
    }

    fun getCurrentMouthOpenness(): Float = lastMouthOpenness

    private var programId: Int = 0
    private var aPositionLoc: Int = -1
    private var aNormalLoc: Int = -1
    private var uMvpMatrixLoc: Int = -1
    private var uMvMatrixLoc: Int = -1
    private var uBaseColorLoc: Int = -1
    private var uLightDirLoc: Int = -1
    private var uLightColorLoc: Int = -1
    private var uShadingModeLoc: Int = -1
    private var uPrivacyModeLoc: Int = -1

    private val projectionMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var startTimeNs: Long = System.nanoTime()

    private class CachedMeshBuffers(
        val vertexBuffer: FloatBuffer,
        val normalBuffer: FloatBuffer,
        val indexBuffer: ShortBuffer,
        val indexCount: Int,
        val colorRgb: Int,
    )

    private class CachedAvatarRig(
        val stateSnapshot: AvatarCustomizationState,
        val head: CachedMeshBuffers,
        val leftIris: CachedMeshBuffers,
        val rightIris: CachedMeshBuffers,
        val nose: CachedMeshBuffers,
        val mouthCavity: CachedMeshBuffers,
        val upperLip: CachedMeshBuffers,
        val lowerLip: CachedMeshBuffers,
        val eyelidL: CachedMeshBuffers,
        val eyelidR: CachedMeshBuffers,
        val eyebrowL: CachedMeshBuffers,
        val eyebrowR: CachedMeshBuffers,
        val hair: CachedMeshBuffers,
        val beard: CachedMeshBuffers?,
        val neck: CachedMeshBuffers,
        val torso: CachedMeshBuffers,
        val outfitAccentSash: CachedMeshBuffers,
        val decorativeBrooch: CachedMeshBuffers?,
        val upperArmL: CachedMeshBuffers,
        val upperArmR: CachedMeshBuffers,
        val forearmL: CachedMeshBuffers,
        val forearmR: CachedMeshBuffers,
        val upperLegL: CachedMeshBuffers,
        val upperLegR: CachedMeshBuffers,
        val lowerLegL: CachedMeshBuffers,
        val lowerLegR: CachedMeshBuffers,
        val shoeL: CachedMeshBuffers?,
        val shoeR: CachedMeshBuffers?,
        val tattooBand: CachedMeshBuffers?,
        val accessories: Map<String, CachedMeshBuffers>,
    )

    private val rigCache = mutableMapOf<AfrinaPersona, CachedAvatarRig>()
    private var cachedFloorEnv: EnvironmentSceneKind? = null
    private var cachedFloorBuffers: CachedMeshBuffers? = null
    private var cachedGlbPath: String? = null
    private var cachedGlbBuffers: List<CachedMeshBuffers> = emptyList()

    fun updateSceneState(
        selectedState: AvatarCustomizationState,
        allStates: List<AvatarCustomizationState>,
        multiPersona: Boolean,
        glbPreview: LoadedGlbModel?,
        showGlbPreview: Boolean,
    ) {
        primaryState = selectedState
        allPersonaStates = allStates
        multiPersonaScene = multiPersona
        loadedGlbPreview = glbPreview
        inspectLoadedGlb = showGlbPreview
    }

    fun updateCamera(yawDeltaDeg: Float, pitchDeltaDeg: Float, zoomFactor: Float) {
        orbitYawDeg = (orbitYawDeg + yawDeltaDeg) % 360f
        orbitPitchDeg = (orbitPitchDeg + pitchDeltaDeg).coerceIn(-35f, 55f)
        cameraDistance = (cameraDistance / zoomFactor).coerceIn(1.1f, 6.0f)
    }

    fun setCameraPreset(preset: CameraPreset) {
        when (preset) {
            CameraPreset.FULL_BODY -> {
                orbitYawDeg = 14f
                orbitPitchDeg = 8f
                cameraDistance = if (multiPersonaScene) 4.1f else 3.05f
                cameraTargetY = 0.92f
            }
            CameraPreset.FACE_CLOSEUP -> {
                orbitYawDeg = 8f
                orbitPitchDeg = 4f
                cameraDistance = 1.15f
                cameraTargetY = 1.56f
            }
            CameraPreset.SIDE_PROFILE -> {
                orbitYawDeg = 72f
                orbitPitchDeg = 6f
                cameraDistance = 2.8f
                cameraTargetY = 0.96f
            }
        }
    }

    /**
     * Captures the next rendered OpenGL ES frame as a real Android Bitmap on the GL thread.
     */
    fun requestSnapshot(onCaptured: (Bitmap?) -> Unit) {
        pendingSnapshotCallback = onCaptured
    }

    private fun captureCurrentFramebuffer(): Bitmap? {
        val w = viewportWidth
        val h = viewportHeight
        if (w <= 1 || h <= 1) return null
        return runCatching {
            val raw = IntArray(w * h)
            val buffer = IntBuffer.wrap(raw)
            buffer.position(0)
            GLES20.glPixelStorei(GLES20.GL_PACK_ALIGNMENT, 1)
            GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buffer)

            val flipped = IntArray(w * h)
            for (row in 0 until h) {
                val srcOffset = row * w
                val dstOffset = (h - 1 - row) * w
                for (col in 0 until w) {
                    val rgba = raw[srcOffset + col]
                    // Convert GL RGBA (little-endian ABGR in Int) to Android ARGB_8888
                    val r = rgba and 0xFF
                    val g = (rgba shr 8) and 0xFF
                    val b = (rgba shr 16) and 0xFF
                    val a = (rgba shr 24) and 0xFF
                    flipped[dstOffset + col] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            Bitmap.createBitmap(flipped, w, h, Bitmap.Config.ARGB_8888)
        }.getOrNull()
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER_CODE)
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER_CODE)
        programId = GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vertexShader)
            GLES20.glAttachShader(prog, fragmentShader)
            GLES20.glLinkProgram(prog)
        }
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)

        aPositionLoc = GLES20.glGetAttribLocation(programId, "aPosition")
        aNormalLoc = GLES20.glGetAttribLocation(programId, "aNormal")
        uMvpMatrixLoc = GLES20.glGetUniformLocation(programId, "uMvpMatrix")
        uMvMatrixLoc = GLES20.glGetUniformLocation(programId, "uMvMatrix")
        uBaseColorLoc = GLES20.glGetUniformLocation(programId, "uBaseColor")
        uLightDirLoc = GLES20.glGetUniformLocation(programId, "uLightDir")
        uLightColorLoc = GLES20.glGetUniformLocation(programId, "uLightColor")
        uShadingModeLoc = GLES20.glGetUniformLocation(programId, "uShadingMode")
        uPrivacyModeLoc = GLES20.glGetUniformLocation(programId, "uPrivacyMode")

        startTimeNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewportWidth, viewportHeight)
        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        Matrix.perspectiveM(projectionMatrix, 0, 42f, aspect, 0.1f, 30f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val state = primaryState ?: return
        val env = state.activeEnvironment
        val skyR = ((env.skyColorRgb shr 16) and 0xFF) / 255f
        val skyG = ((env.skyColorRgb shr 8) and 0xFF) / 255f
        val skyB = (env.skyColorRgb and 0xFF) / 255f

        GLES20.glClearColor(skyR, skyG, skyB, 1.0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        if (programId == 0) return
        GLES20.glUseProgram(programId)

        val yawRad = Math.toRadians(orbitYawDeg.toDouble())
        val pitchRad = Math.toRadians(orbitPitchDeg.toDouble())
        val camX = (cameraDistance * cos(pitchRad) * sin(yawRad)).toFloat()
        val camY = cameraTargetY + (cameraDistance * sin(pitchRad)).toFloat()
        val camZ = (cameraDistance * cos(pitchRad) * cos(yawRad)).toFloat()
        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, 0f, cameraTargetY, 0f, 0f, 1f, 0f)

        val lightR = ((env.lightColorRgb shr 16) and 0xFF) / 255f
        val lightG = ((env.lightColorRgb shr 8) and 0xFF) / 255f
        val lightB = (env.lightColorRgb and 0xFF) / 255f
        GLES20.glUniform3f(uLightDirLoc, 0.45f, 0.78f, 0.65f)
        GLES20.glUniform3f(uLightColorLoc, lightR, lightG, lightB)

        val elapsedSec = (System.nanoTime() - startTimeNs) / 1_000_000_000f

        // Render studio stage pedestal
        val floorBuf = getOrBuildFloor(env)
        Matrix.setIdentityM(modelMatrix, 0)
        if (multiPersonaScene) {
            Matrix.scaleM(modelMatrix, 0, 1.85f, 1.0f, 1.35f)
        }
        drawMesh(floorBuf, shadingMode = 0, privacyMode = 0)

        val glb = loadedGlbPreview
        if (inspectLoadedGlb && glb != null) {
            drawLoadedGlbModel(glb, state, elapsedSec)
        } else if (multiPersonaScene && allPersonaStates.isNotEmpty()) {
            val offsets = mapOf(
                AfrinaPersona.AVA to -0.92f,
                AfrinaPersona.NAFAS to 0.0f,
                AfrinaPersona.RADIN to 0.92f,
            )
            allPersonaStates.forEach { personaState ->
                val xOffset = offsets[personaState.persona] ?: 0f
                drawAvatarRig(personaState, elapsedSec, rootOffsetX = xOffset)
            }
        } else {
            drawAvatarRig(state, elapsedSec, rootOffsetX = 0f)
        }

        val snapshotCb = pendingSnapshotCallback
        if (snapshotCb != null) {
            pendingSnapshotCallback = null
            snapshotCb(captureCurrentFramebuffer())
        }
    }

    private fun drawLoadedGlbModel(
        glb: LoadedGlbModel,
        state: AvatarCustomizationState,
        elapsedSec: Float,
    ) {
        if (cachedGlbPath != glb.assetPath) {
            cachedGlbPath = glb.assetPath
            cachedGlbBuffers = glb.meshes.map { it.toCachedBuffers() }
        }
        val shadingMode = if (state.representationKind == AvatarRepresentationKind.CARTOON_STYLIZED) 1 else 0
        val privacyMode = when {
            state.facePixelationEnabled -> 1
            state.faceBlurEnabled -> 2
            else -> 0
        }
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, 0.95f + sin(elapsedSec * 1.4f) * 0.02f, 0f)
        Matrix.rotateM(modelMatrix, 0, elapsedSec * 22f, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, 1.5f, 1.5f, 1.5f)
        cachedGlbBuffers.forEach { buf ->
            drawMesh(buf, shadingMode = shadingMode, privacyMode = privacyMode)
        }
    }

    private fun drawAvatarRig(
        state: AvatarCustomizationState,
        elapsedSec: Float,
        rootOffsetX: Float,
    ) {
        val rig = getOrBuildRig(state)
        val pose = Procedural3DAvatarRigBuilder.computePose(state.animationState, elapsedSec)
        val heightScale = (state.bodyProportions.heightCm / 176f).coerceIn(0.84f, 1.18f)
        val shadingMode = if (state.representationKind == AvatarRepresentationKind.CARTOON_STYLIZED) 1 else 0
        val facePrivacyMode = when {
            state.facePixelationEnabled -> 1
            state.faceBlurEnabled -> 2
            else -> 0
        }

        val rootMat = FloatArray(16)
        Matrix.setIdentityM(rootMat, 0)
        Matrix.translateM(rootMat, 0, rootOffsetX, 0.88f * heightScale + pose.rootOffsetY, 0f)
        Matrix.rotateM(rootMat, 0, pose.rootYawDeg, 0f, 1f, 0f)
        Matrix.scaleM(rootMat, 0, heightScale, heightScale, heightScale)

        // Torso & Pelvis
        val torsoMat = FloatArray(16)
        System.arraycopy(rootMat, 0, torsoMat, 0, 16)
        Matrix.rotateM(torsoMat, 0, pose.torsoTiltXDeg, 1f, 0f, 0f)
        Matrix.rotateM(torsoMat, 0, pose.torsoTwistYDeg, 0f, 1f, 0f)
        Matrix.scaleM(torsoMat, 0, pose.breathScaleXZ, 1f, pose.breathScaleXZ)
        drawMeshWithMatrix(rig.torso, torsoMat, shadingMode, 0)
        drawMeshWithMatrix(rig.outfitAccentSash, torsoMat, shadingMode, 0)
        rig.decorativeBrooch?.let { drawMeshWithMatrix(it, torsoMat, shadingMode, 0) }
        rig.accessories["necklace"]?.let { drawMeshWithMatrix(it, torsoMat, shadingMode, 0) }
        rig.accessories["piercing_navel"]?.let { drawMeshWithMatrix(it, torsoMat, shadingMode, 0) }

        // Compute real-time lip-sync & periodic eye blink
        val speaking = isSpeakingLive && state.persona == (primaryState?.persona ?: state.persona)
        val mouthOpenness = if (speaking) {
            val s1 = (sin(elapsedSec * 15.2f) * 0.5f + 0.5f)
            val s2 = (sin(elapsedSec * 8.7f + 0.8f) * 0.5f + 0.5f)
            val s3 = (cos(elapsedSec * 21.4f) * 0.5f + 0.5f)
            ((s1 * 0.5f + s2 * 0.35f + s3 * 0.15f) * liveVoiceEnergy).coerceIn(0.08f, 1.0f)
        } else {
            0f
        }
        if (speaking) {
            lastMouthOpenness = mouthOpenness
        }
        val blinkPhase = elapsedSec % 3.6f
        val blinkScaleY = if (blinkPhase in 3.44f..3.58f) {
            val p = (blinkPhase - 3.44f) / 0.14f
            sin(p * Math.PI).toFloat().coerceIn(0.05f, 1.0f)
        } else {
            0.05f
        }
        val talkHeadNod = if (speaking) sin(elapsedSec * 5.2f) * 3.8f * liveVoiceEnergy else 0f
        val talkHeadTurn = if (speaking) sin(elapsedSec * 2.4f) * 4.5f else 0f
        val browLiftY = if (speaking) mouthOpenness * 0.008f else 0f

        // Neck + Head + Hair + Beard + Head Accessories
        val headMat = FloatArray(16)
        System.arraycopy(torsoMat, 0, headMat, 0, 16)
        Matrix.translateM(headMat, 0, 0f, 0.49f, 0f)
        Matrix.rotateM(headMat, 0, pose.headTurnYDeg + talkHeadTurn, 0f, 1f, 0f)
        Matrix.rotateM(headMat, 0, pose.headNodXDeg + talkHeadNod, 1f, 0f, 0f)
        drawMeshWithMatrix(rig.neck, headMat, shadingMode, 0)
        drawMeshWithMatrix(rig.head, headMat, shadingMode, facePrivacyMode)
        drawMeshWithMatrix(rig.nose, headMat, shadingMode, facePrivacyMode)
        drawMeshWithMatrix(rig.leftIris, headMat, shadingMode, facePrivacyMode)
        drawMeshWithMatrix(rig.rightIris, headMat, shadingMode, facePrivacyMode)

        // Blinking eyelids scaled vertically around iris center (y = 0.149f)
        if (blinkScaleY > 0.12f) {
            val lidMat = FloatArray(16)
            System.arraycopy(headMat, 0, lidMat, 0, 16)
            Matrix.translateM(lidMat, 0, 0f, 0.156f, 0f)
            Matrix.scaleM(lidMat, 0, 1f, blinkScaleY, 1f)
            Matrix.translateM(lidMat, 0, 0f, -0.156f, 0f)
            drawMeshWithMatrix(rig.eyelidL, lidMat, shadingMode, facePrivacyMode)
            drawMeshWithMatrix(rig.eyelidR, lidMat, shadingMode, facePrivacyMode)
        }

        // Expressive eyebrows
        val browMat = FloatArray(16)
        System.arraycopy(headMat, 0, browMat, 0, 16)
        Matrix.translateM(browMat, 0, 0f, browLiftY, 0f)
        drawMeshWithMatrix(rig.eyebrowL, browMat, shadingMode, facePrivacyMode)
        drawMeshWithMatrix(rig.eyebrowR, browMat, shadingMode, facePrivacyMode)

        // Real-time lip-synced mouth cavity & animated upper/lower lips
        val cavityMat = FloatArray(16)
        System.arraycopy(headMat, 0, cavityMat, 0, 16)
        Matrix.translateM(cavityMat, 0, 0f, 0.086f, 0f)
        Matrix.scaleM(cavityMat, 0, 0.85f + mouthOpenness * 0.25f, 0.12f + mouthOpenness * 1.45f, 1f)
        Matrix.translateM(cavityMat, 0, 0f, -0.086f, 0f)
        drawMeshWithMatrix(rig.mouthCavity, cavityMat, shadingMode, facePrivacyMode)

        val upperLipMat = FloatArray(16)
        System.arraycopy(headMat, 0, upperLipMat, 0, 16)
        Matrix.translateM(upperLipMat, 0, 0f, mouthOpenness * 0.0045f, 0f)
        drawMeshWithMatrix(rig.upperLip, upperLipMat, shadingMode, facePrivacyMode)

        val lowerLipMat = FloatArray(16)
        System.arraycopy(headMat, 0, lowerLipMat, 0, 16)
        Matrix.translateM(lowerLipMat, 0, 0f, -mouthOpenness * 0.017f, -mouthOpenness * 0.002f)
        drawMeshWithMatrix(rig.lowerLip, lowerLipMat, shadingMode, facePrivacyMode)

        drawMeshWithMatrix(rig.hair, headMat, shadingMode, facePrivacyMode)
        rig.beard?.let { drawMeshWithMatrix(it, headMat, shadingMode, facePrivacyMode) }
        rig.accessories["crown"]?.let { drawMeshWithMatrix(it, headMat, shadingMode, 0) }
        rig.accessories["glasses"]?.let { drawMeshWithMatrix(it, headMat, shadingMode, facePrivacyMode) }
        rig.accessories["veil_mask"]?.let { drawMeshWithMatrix(it, headMat, shadingMode, 0) }
        listOf(
            "earring_l",
            "earring_r",
            "piercing_lip",
            "piercing_cheek",
            "piercing_eyebrow",
            "piercing_nose",
            "piercing_ear_helix",
        ).forEach { key ->
            rig.accessories[key]?.let { drawMeshWithMatrix(it, headMat, shadingMode, 0) }
        }

        val shoulderX = 0.21f * state.bodyProportions.shoulderWidthFactor.toFloat()

        // Left Arm
        val armL = FloatArray(16)
        System.arraycopy(torsoMat, 0, armL, 0, 16)
        Matrix.translateM(armL, 0, -shoulderX, 0.44f, 0f)
        Matrix.rotateM(armL, 0, pose.leftShoulderXDeg, 1f, 0f, 0f)
        Matrix.rotateM(armL, 0, pose.leftShoulderZDeg, 0f, 0f, 1f)
        drawMeshWithMatrix(rig.upperArmL, armL, shadingMode, 0)
        rig.tattooBand?.let { drawMeshWithMatrix(it, armL, shadingMode, 0) }

        val forearmL = FloatArray(16)
        System.arraycopy(armL, 0, forearmL, 0, 16)
        Matrix.translateM(forearmL, 0, 0f, -0.26f, 0f)
        Matrix.rotateM(forearmL, 0, pose.leftElbowXDeg, 1f, 0f, 0f)
        drawMeshWithMatrix(rig.forearmL, forearmL, shadingMode, 0)
        rig.accessories["watch"]?.let { drawMeshWithMatrix(it, forearmL, shadingMode, 0) }

        // Right Arm
        val armR = FloatArray(16)
        System.arraycopy(torsoMat, 0, armR, 0, 16)
        Matrix.translateM(armR, 0, shoulderX, 0.44f, 0f)
        Matrix.rotateM(armR, 0, pose.rightShoulderXDeg, 1f, 0f, 0f)
        Matrix.rotateM(armR, 0, pose.rightShoulderZDeg, 0f, 0f, 1f)
        drawMeshWithMatrix(rig.upperArmR, armR, shadingMode, 0)

        val forearmR = FloatArray(16)
        System.arraycopy(armR, 0, forearmR, 0, 16)
        Matrix.translateM(forearmR, 0, 0f, -0.26f, 0f)
        Matrix.rotateM(forearmR, 0, pose.rightElbowXDeg, 1f, 0f, 0f)
        drawMeshWithMatrix(rig.forearmR, forearmR, shadingMode, 0)

        val hipX = 0.092f * state.bodyProportions.hipsFactor.toFloat().coerceAtMost(1.15f)

        // Left Leg
        val legL = FloatArray(16)
        System.arraycopy(rootMat, 0, legL, 0, 16)
        Matrix.translateM(legL, 0, -hipX, 0.02f, 0f)
        Matrix.rotateM(legL, 0, pose.leftHipXDeg, 1f, 0f, 0f)
        drawMeshWithMatrix(rig.upperLegL, legL, shadingMode, 0)

        val kneeL = FloatArray(16)
        System.arraycopy(legL, 0, kneeL, 0, 16)
        Matrix.translateM(kneeL, 0, 0f, -0.42f, 0f)
        Matrix.rotateM(kneeL, 0, pose.leftKneeXDeg, 1f, 0f, 0f)
        drawMeshWithMatrix(rig.lowerLegL, kneeL, shadingMode, 0)
        rig.shoeL?.let { drawMeshWithMatrix(it, kneeL, shadingMode, 0) }

        // Right Leg
        val legR = FloatArray(16)
        System.arraycopy(rootMat, 0, legR, 0, 16)
        Matrix.translateM(legR, 0, hipX, 0.02f, 0f)
        Matrix.rotateM(legR, 0, pose.rightHipXDeg, 1f, 0f, 0f)
        drawMeshWithMatrix(rig.upperLegR, legR, shadingMode, 0)

        val kneeR = FloatArray(16)
        System.arraycopy(legR, 0, kneeR, 0, 16)
        Matrix.translateM(kneeR, 0, 0f, -0.42f, 0f)
        Matrix.rotateM(kneeR, 0, pose.rightKneeXDeg, 1f, 0f, 0f)
        drawMeshWithMatrix(rig.lowerLegR, kneeR, shadingMode, 0)
        rig.shoeR?.let { drawMeshWithMatrix(it, kneeR, shadingMode, 0) }
    }

    private fun getOrBuildFloor(env: EnvironmentSceneKind): CachedMeshBuffers {
        val existing = cachedFloorBuffers
        if (cachedFloorEnv == env && existing != null) return existing
        val built = Procedural3DAvatarRigBuilder.buildStagePedestal(env.floorColorRgb).toCachedBuffers()
        cachedFloorEnv = env
        cachedFloorBuffers = built
        return built
    }

    private fun getOrBuildRig(state: AvatarCustomizationState): CachedAvatarRig {
        val existing = rigCache[state.persona]
        if (existing != null && existing.stateSnapshot == state) return existing

        val bp = state.bodyProportions
        val limbScale = (0.85f + bp.muscleToneFactor.toFloat() * 0.25f)
        val outfitPrimary = state.currentOutfit.primaryColorRgb
        val outfitAccent = state.currentOutfit.accentColorRgb
        val skinColor = applyMakeupTint(state.skinTone.colorRgb, state.makeupStyle)
        val hasShoes = AccessoryKind.SHOES_AND_BOOTS in state.activeAccessories
        val hasTattoo = AccessoryKind.TEMPORARY_TATTOO in state.activeAccessories || state.activeTattoos.isNotEmpty()

        val (leftIrisMesh, rightIrisMesh) = Procedural3DAvatarRigBuilder.buildEyeIrisMeshes(state)
        val faceMeshes = Procedural3DAvatarRigBuilder.buildFacialExpressionMeshes(state)

        val rig = CachedAvatarRig(
            stateSnapshot = state,
            head = Procedural3DAvatarRigBuilder.buildHeadMesh(state).copy(baseColorRgb = skinColor).toCachedBuffers(),
            leftIris = leftIrisMesh.toCachedBuffers(),
            rightIris = rightIrisMesh.toCachedBuffers(),
            nose = faceMeshes.nose.copy(baseColorRgb = skinColor).toCachedBuffers(),
            mouthCavity = faceMeshes.mouthCavity.toCachedBuffers(),
            upperLip = faceMeshes.upperLip.toCachedBuffers(),
            lowerLip = faceMeshes.lowerLip.toCachedBuffers(),
            eyelidL = faceMeshes.eyelidL.copy(baseColorRgb = skinColor).toCachedBuffers(),
            eyelidR = faceMeshes.eyelidR.copy(baseColorRgb = skinColor).toCachedBuffers(),
            eyebrowL = faceMeshes.eyebrowL.toCachedBuffers(),
            eyebrowR = faceMeshes.eyebrowR.toCachedBuffers(),
            hair = Procedural3DAvatarRigBuilder.buildHairMesh(state).toCachedBuffers(),
            beard = Procedural3DAvatarRigBuilder.buildBeardMesh(state)?.toCachedBuffers(),
            neck = Procedural3DAvatarRigBuilder.buildNeckMesh(state).toCachedBuffers(),
            torso = Procedural3DAvatarRigBuilder.buildTorsoMesh(state).toCachedBuffers(),
            outfitAccentSash = Procedural3DAvatarRigBuilder.createCylinder(
                name = "outfit_accent_belt",
                radiusTop = 0.125f * bp.waistFactor.toFloat(),
                radiusBottom = 0.132f * bp.waistFactor.toFloat(),
                height = 0.05f,
                segments = 18,
                offsetY = 0.14f,
                baseColorRgb = outfitAccent,
            ).toCachedBuffers(),
            decorativeBrooch = Procedural3DAvatarRigBuilder.buildDecorativeAccessoryMesh(state)?.toCachedBuffers(),
            upperArmL = Procedural3DAvatarRigBuilder.buildLimbSegment(
                "upperArmL", 0.044f * limbScale, 0.038f * limbScale, 0.26f, outfitPrimary
            ).toCachedBuffers(),
            upperArmR = Procedural3DAvatarRigBuilder.buildLimbSegment(
                "upperArmR", 0.044f * limbScale, 0.038f * limbScale, 0.26f, outfitPrimary
            ).toCachedBuffers(),
            forearmL = Procedural3DAvatarRigBuilder.buildLimbSegment(
                "forearmL", 0.036f * limbScale, 0.028f * limbScale, 0.24f, state.skinTone.colorRgb
            ).toCachedBuffers(),
            forearmR = Procedural3DAvatarRigBuilder.buildLimbSegment(
                "forearmR", 0.036f * limbScale, 0.028f * limbScale, 0.24f, state.skinTone.colorRgb
            ).toCachedBuffers(),
            upperLegL = Procedural3DAvatarRigBuilder.buildLimbSegment(
                "upperLegL", 0.068f * limbScale, 0.054f * limbScale, 0.42f, outfitPrimary
            ).toCachedBuffers(),
            upperLegR = Procedural3DAvatarRigBuilder.buildLimbSegment(
                "upperLegR", 0.068f * limbScale, 0.054f * limbScale, 0.42f, outfitPrimary
            ).toCachedBuffers(),
            lowerLegL = Procedural3DAvatarRigBuilder.buildLimbSegment(
                "lowerLegL", 0.050f * limbScale, 0.038f * limbScale, 0.41f, outfitPrimary
            ).toCachedBuffers(),
            lowerLegR = Procedural3DAvatarRigBuilder.buildLimbSegment(
                "lowerLegR", 0.050f * limbScale, 0.038f * limbScale, 0.41f, outfitPrimary
            ).toCachedBuffers(),
            shoeL = if (hasShoes) {
                Procedural3DAvatarRigBuilder.createBox(
                    "shoeL", 0.082f, 0.065f, 0.175f, offsetY = -0.43f, offsetZ = 0.042f, baseColorRgb = 0x1A1B1F
                ).toCachedBuffers()
            } else null,
            shoeR = if (hasShoes) {
                Procedural3DAvatarRigBuilder.createBox(
                    "shoeR", 0.082f, 0.065f, 0.175f, offsetY = -0.43f, offsetZ = 0.042f, baseColorRgb = 0x1A1B1F
                ).toCachedBuffers()
            } else null,
            tattooBand = if (hasTattoo) {
                Procedural3DAvatarRigBuilder.createCylinder(
                    "tattooBand", 0.046f * limbScale, 0.045f * limbScale, 0.045f, 12, offsetY = -0.14f, baseColorRgb = 0x1C3A4F
                ).toCachedBuffers()
            } else null,
            accessories = Procedural3DAvatarRigBuilder.buildAccessoryMeshes(state).mapValues { it.value.toCachedBuffers() },
        )
        rigCache[state.persona] = rig
        return rig
    }

    private fun applyMakeupTint(skinRgb: Int, makeup: MakeupStylePreset): Int {
        var r = (skinRgb shr 16) and 0xFF
        var g = (skinRgb shr 8) and 0xFF
        var b = skinRgb and 0xFF
        when (makeup) {
            MakeupStylePreset.NATURAL_DEWY -> Unit
            MakeupStylePreset.SOFT_ROSE -> {
                r = (r + 12).coerceAtMost(255)
                b = (b + 6).coerceAtMost(255)
            }
            MakeupStylePreset.WARM_GLAM -> {
                r = (r + 14).coerceAtMost(255)
                g = (g + 4).coerceAtMost(255)
            }
            MakeupStylePreset.CLASSIC_EDITORIAL -> {
                r = (r + 8).coerceAtMost(255)
                g = (g - 4).coerceAtLeast(0)
            }
        }
        return (r shl 16) or (g shl 8) or b
    }

    private fun drawMeshWithMatrix(
        buffers: CachedMeshBuffers,
        mat: FloatArray,
        shadingMode: Int,
        privacyMode: Int,
    ) {
        System.arraycopy(mat, 0, modelMatrix, 0, 16)
        drawMesh(buffers, shadingMode, privacyMode)
    }

    private fun drawMesh(
        buffers: CachedMeshBuffers,
        shadingMode: Int,
        privacyMode: Int,
    ) {
        Matrix.multiplyMM(mvMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projectionMatrix, 0, mvMatrix, 0)

        GLES20.glUniformMatrix4fv(uMvpMatrixLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uMvMatrixLoc, 1, false, mvMatrix, 0)

        val r = ((buffers.colorRgb shr 16) and 0xFF) / 255f
        val g = ((buffers.colorRgb shr 8) and 0xFF) / 255f
        val b = (buffers.colorRgb and 0xFF) / 255f
        GLES20.glUniform3f(uBaseColorLoc, r, g, b)
        GLES20.glUniform1i(uShadingModeLoc, shadingMode)
        GLES20.glUniform1i(uPrivacyModeLoc, privacyMode)

        buffers.vertexBuffer.position(0)
        GLES20.glEnableVertexAttribArray(aPositionLoc)
        GLES20.glVertexAttribPointer(aPositionLoc, 3, GLES20.GL_FLOAT, false, 0, buffers.vertexBuffer)

        buffers.normalBuffer.position(0)
        GLES20.glEnableVertexAttribArray(aNormalLoc)
        GLES20.glVertexAttribPointer(aNormalLoc, 3, GLES20.GL_FLOAT, false, 0, buffers.normalBuffer)

        buffers.indexBuffer.position(0)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, buffers.indexCount, GLES20.GL_UNSIGNED_SHORT, buffers.indexBuffer)

        GLES20.glDisableVertexAttribArray(aPositionLoc)
        GLES20.glDisableVertexAttribArray(aNormalLoc)
    }

    private fun MeshGeometry3D.toCachedBuffers(): CachedMeshBuffers {
        val vBuf = ByteBuffer.allocateDirect(positions.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(positions)
                position(0)
            }
        val nBuf = ByteBuffer.allocateDirect(normals.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(normals)
                position(0)
            }
        val iBuf = ByteBuffer.allocateDirect(indices.size * 2)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
            .apply {
                put(indices)
                position(0)
            }
        return CachedMeshBuffers(
            vertexBuffer = vBuf,
            normalBuffer = nBuf,
            indexBuffer = iBuf,
            indexCount = indices.size,
            colorRgb = baseColorRgb,
        )
    }

    private fun compileShader(type: Int, shaderCode: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, shaderCode)
        GLES20.glCompileShader(shader)
        return shader
    }

    fun releaseGlResources() {
        rigCache.clear()
        cachedFloorBuffers = null
        cachedGlbBuffers = emptyList()
        if (programId != 0) {
            GLES20.glDeleteProgram(programId)
            programId = 0
        }
    }

    enum class CameraPreset {
        FULL_BODY,
        FACE_CLOSEUP,
        SIDE_PROFILE,
    }

    private companion object {
        private const val VERTEX_SHADER_CODE = """
            uniform mat4 uMvpMatrix;
            uniform mat4 uMvMatrix;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            varying vec3 vNormalView;
            varying vec3 vPosView;
            varying vec3 vLocalPos;

            void main() {
                vLocalPos = aPosition;
                vec4 viewPos = uMvMatrix * vec4(aPosition, 1.0);
                vPosView = viewPos.xyz;
                vNormalView = normalize((uMvMatrix * vec4(aNormal, 0.0)).xyz);
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val FRAGMENT_SHADER_CODE = """
            precision mediump float;
            uniform vec3 uBaseColor;
            uniform vec3 uLightDir;
            uniform vec3 uLightColor;
            uniform int uShadingMode;
            uniform int uPrivacyMode;
            varying vec3 vNormalView;
            varying vec3 vPosView;
            varying vec3 vLocalPos;

            void main() {
                vec3 N = normalize(vNormalView);
                vec3 L = normalize(uLightDir);
                vec3 V = normalize(-vPosView);
                float ndotl = max(dot(N, L), 0.0);

                vec3 color = uBaseColor;
                if (uShadingMode == 1) {
                    // Cartoon / Cel stepped shading + rim highlight
                    float cel = ndotl > 0.68 ? 1.0 : (ndotl > 0.28 ? 0.65 : 0.35);
                    float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0);
                    color = uBaseColor * cel * uLightColor + vec3(0.14, 0.14, 0.18) * rim;
                } else {
                    // Realistic Blinn-Phong shading with warm key & cool fill
                    vec3 H = normalize(L + V);
                    float spec = pow(max(dot(N, H), 0.0), 28.0) * 0.26;
                    vec3 ambient = uBaseColor * 0.34;
                    vec3 diffuse = uBaseColor * uLightColor * ndotl * 0.78;
                    color = ambient + diffuse + vec3(spec);
                }

                if (uPrivacyMode == 1) {
                    // Real-time GLSL face pixelation filter
                    vec2 q = floor(gl_FragCoord.xy / 14.0);
                    float checker = fract(sin(dot(q, vec2(12.9898, 78.233))) * 43758.5453);
                    color = mix(color, vec3(0.28, 0.32, 0.38), 0.55) * (0.72 + 0.35 * checker);
                } else if (uPrivacyMode == 2) {
                    // Real-time GLSL face blur / frosted privacy shield
                    float frost = 0.5 + 0.5 * sin(vLocalPos.x * 48.0) * cos(vLocalPos.y * 48.0);
                    color = mix(color, vec3(0.65, 0.70, 0.78), 0.68 + 0.12 * frost);
                }

                gl_FragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
            }
        """
    }
}
