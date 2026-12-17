package com.example

import com.example.afrina.core.avatar.AccessoryKind
import com.example.afrina.core.avatar.AvatarAnimationState
import com.example.afrina.core.avatar.AvatarCustomizationEngine
import com.example.afrina.core.avatar.BeardStylePreset
import com.example.afrina.core.avatar.InMemoryAvatarPersistenceStore
import com.example.afrina.core.avatar3d.GlbModelLoader
import com.example.afrina.core.avatar3d.Procedural3DAvatarRigBuilder
import com.example.afrina.core.model.AfrinaPersona
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File

class Avatar3DPipelineTest {

    @Test
    fun `test_reference_avatar glb loads valid gltf2 meshes vertices normals and triangles`() {
        val candidates = listOf(
            File("src/main/assets/avatars/test_reference_avatar.glb"),
            File("app/src/main/assets/avatars/test_reference_avatar.glb"),
        )
        val glbFile = candidates.firstOrNull { it.exists() }
        assertNotNull("Expected test_reference_avatar.glb to exist in assets/avatars/", glbFile)

        val result = glbFile!!.inputStream().use { stream ->
            GlbModelLoader.parseGlbStream(stream, "avatars/test_reference_avatar.glb")
        }
        assertTrue("Expected GLB parse success but failed: ${result.exceptionOrNull()}", result.isSuccess)
        val model = result.getOrThrow()
        assertEquals(2, model.gltfVersion)
        assertEquals(2, model.meshes.size)
        assertTrue("Expected > 200 vertices, got ${model.totalVertices}", model.totalVertices > 200)
        assertTrue("Expected > 300 triangles, got ${model.totalTriangles}", model.totalTriangles > 300)
        model.meshes.forEach { mesh ->
            assertEquals(mesh.positions.size, mesh.normals.size)
            assertTrue(mesh.indices.isNotEmpty())
        }
    }

    @Test
    fun `glb loader fails cleanly on corrupt or non-glb bytes`() {
        val invalid = ByteArrayInputStream("NOT_A_GLB_FILE_12345".toByteArray())
        val result = GlbModelLoader.parseGlbStream(invalid, "bad.glb")
        assertTrue(result.isFailure)
    }

    @Test
    fun `procedural 3d rig builds distinct geometry and valid skeletal poses for all personas and animations`() {
        val engine = AvatarCustomizationEngine(InMemoryAvatarPersistenceStore())
        val nafas = engine.getState(AfrinaPersona.NAFAS)!!
        val ava = engine.getState(AfrinaPersona.AVA)!!
        val radin = engine.getState(AfrinaPersona.RADIN)!!

        val avaTorso = Procedural3DAvatarRigBuilder.buildTorsoMesh(ava)
        val radinTorso = Procedural3DAvatarRigBuilder.buildTorsoMesh(radin)
        assertTrue(avaTorso.vertexCount > 40)
        assertTrue(radinTorso.triangleCount > 60)

        // Radin shoulders should be wider than Ava shoulders in actual generated 3D vertices
        val avaMaxX = avaTorso.positions.filterIndexed { idx, _ -> idx % 3 == 0 }.maxOrNull() ?: 0f
        val radinMaxX = radinTorso.positions.filterIndexed { idx, _ -> idx % 3 == 0 }.maxOrNull() ?: 0f
        assertTrue("Radin maxX ($radinMaxX) should exceed Ava maxX ($avaMaxX)", radinMaxX > avaMaxX)

        // Beard mesh only generated when beardStyle != CLEAN_SHAVEN
        assertNull(Procedural3DAvatarRigBuilder.buildBeardMesh(nafas))
        assertNotNull(Procedural3DAvatarRigBuilder.buildBeardMesh(radin.copy(beardStyle = BeardStylePreset.FULL_GROOMED)))

        // Accessories build 3D geometry
        val accState = ava.copy(
            activeAccessories = setOf(
                AccessoryKind.CROWN_TIARA_HEADBAND,
                AccessoryKind.SUNGLASSES_AND_OPTICAL,
                AccessoryKind.GULF_VEIL_MASK,
                AccessoryKind.WATCHES_AND_JEWELRY,
            )
        )
        val accMeshes = Procedural3DAvatarRigBuilder.buildAccessoryMeshes(accState)
        assertEquals(setOf("crown", "glasses", "veil_mask", "watch", "necklace"), accMeshes.keys)

        // All animation states produce finite skeletal pose angles
        AvatarAnimationState.entries.forEach { anim ->
            val pose = Procedural3DAvatarRigBuilder.computePose(anim, 1.25f)
            assertFalse(pose.rootOffsetY.isNaN())
            assertFalse(pose.leftHipXDeg.isNaN())
            assertFalse(pose.rightShoulderZDeg.isNaN())
        }
    }
}
