package com.example.afrina.core.avatar3d

import com.example.afrina.core.avatar.AccessoryKind
import com.example.afrina.core.avatar.AvatarAnimationState
import com.example.afrina.core.avatar.AvatarCustomizationState
import com.example.afrina.core.avatar.BeardStylePreset
import com.example.afrina.core.avatar.BodyProportionsConfig
import com.example.afrina.core.avatar.ClothingCategory
import com.example.afrina.core.avatar.HairStylePreset
import com.example.afrina.core.avatar.PiercingLocation
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class AvatarRigPose(
    val rootOffsetY: Float = 0f,
    val rootYawDeg: Float = 0f,
    val torsoTiltXDeg: Float = 0f,
    val torsoTwistYDeg: Float = 0f,
    val headNodXDeg: Float = 0f,
    val headTurnYDeg: Float = 0f,
    val leftShoulderXDeg: Float = 0f,
    val leftShoulderZDeg: Float = 10f,
    val leftElbowXDeg: Float = -8f,
    val rightShoulderXDeg: Float = 0f,
    val rightShoulderZDeg: Float = -10f,
    val rightElbowXDeg: Float = -8f,
    val leftHipXDeg: Float = 0f,
    val leftKneeXDeg: Float = 0f,
    val rightHipXDeg: Float = 0f,
    val rightKneeXDeg: Float = 0f,
    val breathScaleXZ: Float = 1f,
)

data class Avatar3DPartMesh(
    val partId: String,
    val geometry: MeshGeometry3D,
    val colorRgb: Int,
    val isFacePart: Boolean = false,
)

/**
 * Generates real 3D indexed triangle meshes and skeletal animation poses
 * driven by each persona's [BodyProportionsConfig], wardrobe, hair, and accessories.
 */
object Procedural3DAvatarRigBuilder {

    fun computePose(animationState: AvatarAnimationState, elapsedSec: Float): AvatarRigPose {
        val breath = sin(elapsedSec * 2.1f)
        val slowSway = sin(elapsedSec * 1.1f)
        return when (animationState) {
            AvatarAnimationState.IDLE -> AvatarRigPose(
                rootOffsetY = breath * 0.008f,
                torsoTwistYDeg = slowSway * 2.5f,
                headTurnYDeg = sin(elapsedSec * 0.8f) * 6f,
                headNodXDeg = breath * 1.5f,
                leftShoulderZDeg = 11f + breath * 1.2f,
                rightShoulderZDeg = -11f - breath * 1.2f,
                leftElbowXDeg = -10f,
                rightElbowXDeg = -10f,
                breathScaleXZ = 1f + breath * 0.015f,
            )

            AvatarAnimationState.STANDING -> AvatarRigPose(
                rootOffsetY = breath * 0.004f,
                headNodXDeg = breath * 0.8f,
                leftShoulderZDeg = 9f,
                rightShoulderZDeg = -9f,
                leftElbowXDeg = -6f,
                rightElbowXDeg = -6f,
                breathScaleXZ = 1f + breath * 0.01f,
            )

            AvatarAnimationState.WALKING -> {
                val cycle = sin(elapsedSec * 4.5f)
                val bounce = kotlin.math.abs(cos(elapsedSec * 4.5f)) * 0.025f
                AvatarRigPose(
                    rootOffsetY = bounce,
                    torsoTiltXDeg = 4f,
                    torsoTwistYDeg = cycle * 6f,
                    headTurnYDeg = -cycle * 3f,
                    leftShoulderXDeg = -cycle * 28f,
                    rightShoulderXDeg = cycle * 28f,
                    leftElbowXDeg = -22f - (-cycle).coerceAtLeast(0f) * 18f,
                    rightElbowXDeg = -22f - cycle.coerceAtLeast(0f) * 18f,
                    leftHipXDeg = cycle * 30f,
                    leftKneeXDeg = (-cycle).coerceAtLeast(0f) * 35f,
                    rightHipXDeg = -cycle * 30f,
                    rightKneeXDeg = cycle.coerceAtLeast(0f) * 35f,
                    breathScaleXZ = 1.01f,
                )
            }

            AvatarAnimationState.SITTING -> AvatarRigPose(
                rootOffsetY = -0.38f,
                torsoTiltXDeg = -4f + breath * 1f,
                headTurnYDeg = sin(elapsedSec * 0.9f) * 5f,
                leftShoulderXDeg = -22f,
                leftShoulderZDeg = 14f,
                leftElbowXDeg = -55f,
                rightShoulderXDeg = -22f,
                rightShoulderZDeg = -14f,
                rightElbowXDeg = -55f,
                leftHipXDeg = -84f,
                leftKneeXDeg = 86f,
                rightHipXDeg = -84f,
                rightKneeXDeg = 86f,
            )

            AvatarAnimationState.WAVING -> {
                val wave = sin(elapsedSec * 6.0f)
                AvatarRigPose(
                    rootOffsetY = breath * 0.006f,
                    headTurnYDeg = 8f,
                    headNodXDeg = -3f,
                    leftShoulderZDeg = 12f,
                    leftElbowXDeg = -10f,
                    rightShoulderXDeg = -18f,
                    rightShoulderZDeg = -132f + wave * 14f,
                    rightElbowXDeg = -42f + wave * 18f,
                )
            }

            AvatarAnimationState.MODELING_POSE -> {
                val turn = sin(elapsedSec * 0.9f) * 18f
                AvatarRigPose(
                    rootOffsetY = breath * 0.006f,
                    rootYawDeg = turn,
                    torsoTiltXDeg = -3f,
                    torsoTwistYDeg = -turn * 0.35f,
                    headTurnYDeg = -turn * 0.5f,
                    leftShoulderZDeg = 34f,
                    leftElbowXDeg = -65f,
                    rightShoulderZDeg = -14f,
                    rightElbowXDeg = -18f,
                    leftHipXDeg = -6f,
                    rightHipXDeg = 6f,
                    rightKneeXDeg = 10f,
                )
            }
        }
    }

    fun buildStagePedestal(floorColorRgb: Int): MeshGeometry3D {
        return createCylinder(
            name = "stage_pedestal",
            radiusTop = 0.82f,
            radiusBottom = 0.88f,
            height = 0.08f,
            segments = 28,
            offsetY = -0.04f,
            baseColorRgb = floorColorRgb,
        )
    }

    fun buildHeadMesh(state: AvatarCustomizationState): MeshGeometry3D {
        return createEllipsoid(
            name = "head",
            rx = 0.105f,
            ry = 0.13f,
            rz = 0.115f,
            latSegs = 16,
            lonSegs = 20,
            offsetY = 0.13f,
            baseColorRgb = state.skinTone.colorRgb,
        )
    }

    fun buildHairMesh(state: AvatarCustomizationState): MeshGeometry3D {
        val (rx, ry, rz, offsetY) = when (state.hairStyle) {
            HairStylePreset.LONG_FLOWING -> listOf(0.125f, 0.21f, 0.132f, 0.11f)
            HairStylePreset.CURLY_VOLUME -> listOf(0.138f, 0.155f, 0.142f, 0.16f)
            HairStylePreset.SLEEK_UPDO -> listOf(0.112f, 0.155f, 0.122f, 0.175f)
            HairStylePreset.ATHLETIC_FADE -> listOf(0.108f, 0.085f, 0.116f, 0.195f)
            HairStylePreset.CLASSIC_TAPER -> listOf(0.112f, 0.095f, 0.120f, 0.188f)
            HairStylePreset.EXECUTIVE_BOB -> listOf(0.118f, 0.145f, 0.124f, 0.155f)
        }
        return createEllipsoid(
            name = "hair_${state.hairStyle.name}",
            rx = rx,
            ry = ry,
            rz = rz,
            latSegs = 14,
            lonSegs = 18,
            offsetY = offsetY,
            offsetZ = -0.014f,
            baseColorRgb = state.hairColor.colorRgb,
        )
    }

    fun buildBeardMesh(state: AvatarCustomizationState): MeshGeometry3D? {
        if (state.beardStyle == BeardStylePreset.CLEAN_SHAVEN) return null
        val scale = when (state.beardStyle) {
            BeardStylePreset.DESIGNER_STUBBLE -> 0.99f
            BeardStylePreset.SHORT_BOXED -> 1.04f
            BeardStylePreset.FULL_GROOMED -> 1.12f
            BeardStylePreset.CLEAN_SHAVEN -> return null
        }
        return createEllipsoid(
            name = "beard",
            rx = 0.082f * scale,
            ry = 0.068f * scale,
            rz = 0.088f * scale,
            latSegs = 10,
            lonSegs = 14,
            offsetY = 0.072f,
            offsetZ = 0.032f,
            baseColorRgb = state.hairColor.colorRgb,
        )
    }

    fun buildNeckMesh(state: AvatarCustomizationState): MeshGeometry3D {
        return createCylinder(
            name = "neck",
            radiusTop = 0.052f,
            radiusBottom = 0.058f,
            height = 0.10f,
            segments = 14,
            offsetY = 0.04f,
            baseColorRgb = state.skinTone.colorRgb,
        )
    }

    fun buildTorsoMesh(state: AvatarCustomizationState): MeshGeometry3D {
        val bp = state.bodyProportions
        val shoulderHalfW = 0.21f * bp.shoulderWidthFactor.toFloat()
        val chestRadius = 0.145f * bp.bustOrChestFactor.toFloat()
        val waistRadius = 0.115f * bp.waistFactor.toFloat()
        val hipRadius = 0.15f * bp.hipsFactor.toFloat()
        // Sculpted multi-ring torso capturing hourglass / athletic / executive silhouette
        return createSculptedTorso(
            name = "torso",
            rings = listOf(
                TorsoRing(y = 0.00f, rx = hipRadius, rz = hipRadius * 0.72f),
                TorsoRing(y = 0.14f, rx = waistRadius, rz = waistRadius * 0.74f),
                TorsoRing(y = 0.31f, rx = chestRadius * 1.15f, rz = chestRadius * 0.78f),
                TorsoRing(y = 0.44f, rx = shoulderHalfW, rz = 0.105f * bp.bustOrChestFactor.toFloat()),
                TorsoRing(y = 0.49f, rx = 0.07f, rz = 0.065f),
            ),
            segments = 20,
            baseColorRgb = state.currentOutfit.primaryColorRgb,
        )
    }

    fun buildLimbSegment(
        name: String,
        radiusTop: Float,
        radiusBottom: Float,
        length: Float,
        colorRgb: Int,
    ): MeshGeometry3D {
        return createCylinder(
            name = name,
            radiusTop = radiusTop,
            radiusBottom = radiusBottom,
            height = length,
            segments = 12,
            offsetY = -length / 2f,
            baseColorRgb = colorRgb,
        )
    }

    fun buildAccessoryMeshes(state: AvatarCustomizationState): Map<String, MeshGeometry3D> {
        val map = mutableMapOf<String, MeshGeometry3D>()
        val acc = state.activeAccessories
        if (AccessoryKind.CROWN_TIARA_HEADBAND in acc) {
            map["crown"] = createCylinder(
                name = "crown",
                radiusTop = 0.095f,
                radiusBottom = 0.082f,
                height = 0.055f,
                segments = 16,
                offsetY = 0.255f,
                baseColorRgb = 0xFFD700,
            )
        }
        if (AccessoryKind.SUNGLASSES_AND_OPTICAL in acc) {
            map["glasses"] = createBox(
                name = "glasses",
                wx = 0.175f,
                hy = 0.036f,
                dz = 0.03f,
                offsetY = 0.145f,
                offsetZ = 0.105f,
                baseColorRgb = 0x111116,
            )
        }
        if (AccessoryKind.GULF_VEIL_MASK in acc) {
            map["veil_mask"] = createBox(
                name = "veil_mask",
                wx = 0.185f,
                hy = 0.068f,
                dz = 0.045f,
                offsetY = 0.10f,
                offsetZ = 0.10f,
                baseColorRgb = state.currentOutfit.accentColorRgb,
            )
        }
        if (AccessoryKind.WATCHES_AND_JEWELRY in acc || AccessoryKind.EARRINGS_NECKLACE in acc) {
            map["necklace"] = createCylinder(
                name = "necklace",
                radiusTop = 0.066f,
                radiusBottom = 0.072f,
                height = 0.02f,
                segments = 16,
                offsetY = 0.475f,
                baseColorRgb = 0xFFD700,
            )
        }
        if (AccessoryKind.WATCHES_AND_JEWELRY in acc) {
            map["watch"] = createCylinder(
                name = "watch",
                radiusTop = 0.044f,
                radiusBottom = 0.044f,
                height = 0.028f,
                segments = 12,
                offsetY = -0.23f,
                baseColorRgb = 0xE5C158,
            )
        }
        if (AccessoryKind.EARRINGS_NECKLACE in acc) {
            map["earring_l"] = createShiftedBox(
                name = "earring_l",
                wx = 0.014f, hy = 0.032f, dz = 0.014f,
                offsetX = -0.106f, offsetY = 0.118f, offsetZ = 0.004f,
                baseColorRgb = 0xFFD700,
            )
            map["earring_r"] = createShiftedBox(
                name = "earring_r",
                wx = 0.014f, hy = 0.032f, dz = 0.014f,
                offsetX = 0.106f, offsetY = 0.118f, offsetZ = 0.004f,
                baseColorRgb = 0xFFD700,
            )
        }
        if (PiercingLocation.LIP in state.activePiercings) {
            map["piercing_lip"] = createShiftedBox(
                name = "piercing_lip",
                wx = 0.012f, hy = 0.012f, dz = 0.012f,
                offsetX = 0.018f, offsetY = 0.082f, offsetZ = 0.111f,
                baseColorRgb = 0xE8EEF5,
            )
        }
        if (PiercingLocation.CHEEK in state.activePiercings) {
            map["piercing_cheek"] = createShiftedBox(
                name = "piercing_cheek",
                wx = 0.012f, hy = 0.012f, dz = 0.012f,
                offsetX = 0.068f, offsetY = 0.112f, offsetZ = 0.086f,
                baseColorRgb = 0xFFE680,
            )
        }
        if (PiercingLocation.EYEBROW in state.activePiercings) {
            map["piercing_eyebrow"] = createShiftedBox(
                name = "piercing_eyebrow",
                wx = 0.011f, hy = 0.014f, dz = 0.011f,
                offsetX = 0.056f, offsetY = 0.174f, offsetZ = 0.098f,
                baseColorRgb = 0xE8EEF5,
            )
        }
        if (PiercingLocation.NOSE in state.activePiercings) {
            map["piercing_nose"] = createShiftedBox(
                name = "piercing_nose",
                wx = 0.012f, hy = 0.012f, dz = 0.012f,
                offsetX = 0.014f, offsetY = 0.118f, offsetZ = 0.115f,
                baseColorRgb = 0xFFD700,
            )
        }
        if (PiercingLocation.EAR_HELIX in state.activePiercings) {
            map["piercing_ear_helix"] = createShiftedBox(
                name = "piercing_ear_helix",
                wx = 0.012f, hy = 0.012f, dz = 0.012f,
                offsetX = -0.107f, offsetY = 0.156f, offsetZ = -0.008f,
                baseColorRgb = 0xE8EEF5,
            )
        }
        if (PiercingLocation.NAVEL in state.activePiercings) {
            map["piercing_navel"] = createShiftedBox(
                name = "piercing_navel",
                wx = 0.014f, hy = 0.014f, dz = 0.012f,
                offsetX = 0f, offsetY = 0.105f, offsetZ = 0.092f * state.bodyProportions.waistFactor.toFloat(),
                baseColorRgb = 0xFFD700,
            )
        }
        return map
    }

    private fun createShiftedBox(
        name: String,
        wx: Float,
        hy: Float,
        dz: Float,
        offsetX: Float,
        offsetY: Float,
        offsetZ: Float,
        baseColorRgb: Int,
    ): MeshGeometry3D {
        return createBox(name, wx, hy, dz, offsetY = offsetY, offsetZ = offsetZ, baseColorRgb = baseColorRgb).let { mesh ->
            val shifted = mesh.positions.copyOf()
            var i = 0
            while (i < shifted.size) {
                shifted[i] += offsetX
                i += 3
            }
            mesh.copy(positions = shifted)
        }
    }

    fun buildEyeIrisMeshes(state: AvatarCustomizationState): Pair<MeshGeometry3D, MeshGeometry3D> {
        val color = state.eyeLensColor.colorRgb
        val left = createBox(
            name = "left_iris",
            wx = 0.022f,
            hy = 0.018f,
            dz = 0.014f,
            offsetY = 0.146f,
            offsetZ = 0.109f,
            baseColorRgb = color,
        ).let { mesh ->
            val shifted = mesh.positions.copyOf()
            var i = 0
            while (i < shifted.size) {
                shifted[i] -= 0.036f
                i += 3
            }
            mesh.copy(positions = shifted)
        }
        val right = createBox(
            name = "right_iris",
            wx = 0.022f,
            hy = 0.018f,
            dz = 0.014f,
            offsetY = 0.146f,
            offsetZ = 0.109f,
            baseColorRgb = color,
        ).let { mesh ->
            val shifted = mesh.positions.copyOf()
            var i = 0
            while (i < shifted.size) {
                shifted[i] += 0.036f
                i += 3
            }
            mesh.copy(positions = shifted)
        }
        return left to right
    }

    fun buildDecorativeAccessoryMesh(state: AvatarCustomizationState): MeshGeometry3D? {
        if (AccessoryKind.DECORATIVE_ACCESSORY !in state.activeAccessories) return null
        return createBox(
            name = "decorative_brooch",
            wx = 0.036f,
            hy = 0.036f,
            dz = 0.02f,
            offsetY = 0.36f,
            offsetZ = 0.128f,
            baseColorRgb = 0xE5C158,
        )
    }

    data class FacialExpressionMeshes(
        val nose: MeshGeometry3D,
        val mouthCavity: MeshGeometry3D,
        val upperLip: MeshGeometry3D,
        val lowerLip: MeshGeometry3D,
        val eyelidL: MeshGeometry3D,
        val eyelidR: MeshGeometry3D,
        val eyebrowL: MeshGeometry3D,
        val eyebrowR: MeshGeometry3D,
    )

    fun buildFacialExpressionMeshes(state: AvatarCustomizationState): FacialExpressionMeshes {
        val skinColor = state.skinTone.colorRgb
        val browColor = state.hairColor.colorRgb
        val lipColor = when (state.makeupStyle) {
            com.example.afrina.core.avatar.MakeupStylePreset.SOFT_ROSE -> 0xD46A7E
            com.example.afrina.core.avatar.MakeupStylePreset.WARM_GLAM -> 0xB84A4A
            com.example.afrina.core.avatar.MakeupStylePreset.CLASSIC_EDITORIAL -> 0x9E2A3B
            com.example.afrina.core.avatar.MakeupStylePreset.NATURAL_DEWY -> 0xC67B78
        }
        return FacialExpressionMeshes(
            nose = createShiftedBox(
                name = "nose",
                wx = 0.020f, hy = 0.030f, dz = 0.022f,
                offsetX = 0f, offsetY = 0.122f, offsetZ = 0.111f,
                baseColorRgb = skinColor,
            ),
            mouthCavity = createShiftedBox(
                name = "mouth_cavity",
                wx = 0.044f, hy = 0.014f, dz = 0.010f,
                offsetX = 0f, offsetY = 0.086f, offsetZ = 0.104f,
                baseColorRgb = 0x2B0B10,
            ),
            upperLip = createShiftedBox(
                name = "upper_lip",
                wx = 0.048f, hy = 0.0085f, dz = 0.014f,
                offsetX = 0f, offsetY = 0.091f, offsetZ = 0.109f,
                baseColorRgb = lipColor,
            ),
            lowerLip = createShiftedBox(
                name = "lower_lip",
                wx = 0.044f, hy = 0.009f, dz = 0.014f,
                offsetX = 0f, offsetY = 0.081f, offsetZ = 0.108f,
                baseColorRgb = lipColor,
            ),
            eyelidL = createShiftedBox(
                name = "eyelid_l",
                wx = 0.028f, hy = 0.022f, dz = 0.016f,
                offsetX = -0.036f, offsetY = 0.149f, offsetZ = 0.111f,
                baseColorRgb = skinColor,
            ),
            eyelidR = createShiftedBox(
                name = "eyelid_r",
                wx = 0.028f, hy = 0.022f, dz = 0.016f,
                offsetX = 0.036f, offsetY = 0.149f, offsetZ = 0.111f,
                baseColorRgb = skinColor,
            ),
            eyebrowL = createShiftedBox(
                name = "eyebrow_l",
                wx = 0.032f, hy = 0.007f, dz = 0.012f,
                offsetX = -0.036f, offsetY = 0.172f, offsetZ = 0.106f,
                baseColorRgb = browColor,
            ),
            eyebrowR = createShiftedBox(
                name = "eyebrow_r",
                wx = 0.032f, hy = 0.007f, dz = 0.012f,
                offsetX = 0.036f, offsetY = 0.172f, offsetZ = 0.106f,
                baseColorRgb = browColor,
            ),
        )
    }

    private data class TorsoRing(val y: Float, val rx: Float, val rz: Float)

    private fun createSculptedTorso(
        name: String,
        rings: List<TorsoRing>,
        segments: Int,
        baseColorRgb: Int,
    ): MeshGeometry3D {
        val vertsPerRing = segments + 1
        val pos = FloatArray(rings.size * vertsPerRing * 3)
        val norm = FloatArray(rings.size * vertsPerRing * 3)
        val idxList = mutableListOf<Short>()

        for (r in rings.indices) {
            val ring = rings[r]
            for (s in 0..segments) {
                val theta = (s.toFloat() / segments) * (2f * PI.toFloat())
                val c = cos(theta)
                val sn = sin(theta)
                val x = ring.rx * c
                val z = ring.rz * sn
                val vi = (r * vertsPerRing + s) * 3
                pos[vi] = x
                pos[vi + 1] = ring.y
                pos[vi + 2] = z

                val len = sqrt(c * c + sn * sn).coerceAtLeast(1e-5f)
                norm[vi] = c / len
                norm[vi + 1] = 0.1f
                norm[vi + 2] = sn / len
            }
        }

        for (r in 0 until rings.size - 1) {
            for (s in 0 until segments) {
                val a = (r * vertsPerRing + s).toShort()
                val b = ((r + 1) * vertsPerRing + s).toShort()
                val c = ((r + 1) * vertsPerRing + s + 1).toShort()
                val d = (r * vertsPerRing + s + 1).toShort()
                idxList.add(a); idxList.add(d); idxList.add(b)
                idxList.add(b); idxList.add(d); idxList.add(c)
            }
        }

        return MeshGeometry3D(
            name = name,
            positions = pos,
            normals = norm,
            indices = idxList.toShortArray(),
            baseColorRgb = baseColorRgb,
        )
    }

    fun createEllipsoid(
        name: String,
        rx: Float,
        ry: Float,
        rz: Float,
        latSegs: Int,
        lonSegs: Int,
        offsetY: Float = 0f,
        offsetZ: Float = 0f,
        baseColorRgb: Int,
    ): MeshGeometry3D {
        val verts = mutableListOf<Float>()
        val norms = mutableListOf<Float>()
        val idxs = mutableListOf<Short>()

        for (lat in 0..latSegs) {
            val phi = (lat.toFloat() / latSegs) * PI.toFloat()
            val sinPhi = sin(phi)
            val cosPhi = cos(phi)
            for (lon in 0..lonSegs) {
                val theta = (lon.toFloat() / lonSegs) * 2f * PI.toFloat()
                val x = sinPhi * cos(theta)
                val y = cosPhi
                val z = sinPhi * sin(theta)
                verts.add(x * rx)
                verts.add(y * ry + offsetY)
                verts.add(z * rz + offsetZ)
                val len = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-5f)
                norms.add(x / len)
                norms.add(y / len)
                norms.add(z / len)
            }
        }

        val stride = lonSegs + 1
        for (lat in 0 until latSegs) {
            for (lon in 0 until lonSegs) {
                val a = (lat * stride + lon).toShort()
                val b = ((lat + 1) * stride + lon).toShort()
                val c = ((lat + 1) * stride + lon + 1).toShort()
                val d = (lat * stride + lon + 1).toShort()
                idxs.add(a); idxs.add(d); idxs.add(b)
                idxs.add(b); idxs.add(d); idxs.add(c)
            }
        }

        return MeshGeometry3D(
            name = name,
            positions = verts.toFloatArray(),
            normals = norms.toFloatArray(),
            indices = idxs.toShortArray(),
            baseColorRgb = baseColorRgb,
        )
    }

    fun createCylinder(
        name: String,
        radiusTop: Float,
        radiusBottom: Float,
        height: Float,
        segments: Int,
        offsetY: Float = 0f,
        baseColorRgb: Int,
    ): MeshGeometry3D {
        val halfH = height / 2f
        val verts = mutableListOf<Float>()
        val norms = mutableListOf<Float>()
        val idxs = mutableListOf<Short>()

        for (ring in 0..1) {
            val y = if (ring == 0) -halfH + offsetY else halfH + offsetY
            val r = if (ring == 0) radiusBottom else radiusTop
            for (s in 0..segments) {
                val theta = (s.toFloat() / segments) * 2f * PI.toFloat()
                val c = cos(theta)
                val sn = sin(theta)
                verts.add(r * c)
                verts.add(y)
                verts.add(r * sn)
                norms.add(c)
                norms.add(0f)
                norms.add(sn)
            }
        }

        val stride = segments + 1
        for (s in 0 until segments) {
            val a = s.toShort()
            val b = (stride + s).toShort()
            val c = (stride + s + 1).toShort()
            val d = (s + 1).toShort()
            idxs.add(a); idxs.add(d); idxs.add(b)
            idxs.add(b); idxs.add(d); idxs.add(c)
        }

        return MeshGeometry3D(
            name = name,
            positions = verts.toFloatArray(),
            normals = norms.toFloatArray(),
            indices = idxs.toShortArray(),
            baseColorRgb = baseColorRgb,
        )
    }

    fun createBox(
        name: String,
        wx: Float,
        hy: Float,
        dz: Float,
        offsetY: Float = 0f,
        offsetZ: Float = 0f,
        baseColorRgb: Int,
    ): MeshGeometry3D {
        val hx = wx / 2f
        val hyHalf = hy / 2f
        val hz = dz / 2f
        val pos = floatArrayOf(
            // Front
            -hx, -hyHalf + offsetY, hz + offsetZ,
            hx, -hyHalf + offsetY, hz + offsetZ,
            hx, hyHalf + offsetY, hz + offsetZ,
            -hx, hyHalf + offsetY, hz + offsetZ,
            // Back
            -hx, -hyHalf + offsetY, -hz + offsetZ,
            -hx, hyHalf + offsetY, -hz + offsetZ,
            hx, hyHalf + offsetY, -hz + offsetZ,
            hx, -hyHalf + offsetY, -hz + offsetZ,
        )
        val norm = floatArrayOf(
            0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f,
            0f, 0f, -1f, 0f, 0f, -1f, 0f, 0f, -1f, 0f, 0f, -1f,
        )
        val idx = shortArrayOf(
            0, 1, 2, 0, 2, 3,
            4, 5, 6, 4, 6, 7,
            3, 2, 6, 3, 6, 5,
            0, 4, 7, 0, 7, 1,
            1, 7, 6, 1, 6, 2,
            0, 3, 5, 0, 5, 4,
        )
        return MeshGeometry3D(name, pos, norm, idx, baseColorRgb)
    }

    fun buildOutfitHeadCoverMesh(state: AvatarCustomizationState): MeshGeometry3D? {
        if (state.currentOutfit.category != ClothingCategory.MODEST_AND_HIJAB) return null
        return createEllipsoid(
            name = "head_cover_${state.currentOutfit.itemId}",
            rx = 0.125f,
            ry = 0.15f,
            rz = 0.128f,
            latSegs = 14,
            lonSegs = 18,
            offsetY = 0.15f,
            baseColorRgb = state.currentOutfit.primaryColorRgb,
        )
    }
}
