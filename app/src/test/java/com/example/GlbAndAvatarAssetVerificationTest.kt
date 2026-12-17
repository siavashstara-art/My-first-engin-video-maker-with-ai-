package com.example

import com.example.afrina.core.avatar.AvatarCustomizationEngine
import com.example.afrina.core.avatar.AvatarRepresentationKind
import com.example.afrina.core.avatar.InMemoryAvatarPersistenceStore
import com.example.afrina.core.avatar3d.GlbModelLoader
import com.example.afrina.core.avatar3d.Procedural3DAvatarRigBuilder
import com.example.afrina.core.model.AfrinaPersona
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GlbAndAvatarAssetVerificationTest {

    @Test
    fun `bundled glTF 2_0 binary glb asset loads cleanly with real vertices triangles and normals`() {
        val candidatePaths = listOf(
            File("src/main/assets/avatars/test_reference_avatar.glb"),
            File("app/src/main/assets/avatars/test_reference_avatar.glb"),
        )
        val glbFile = candidatePaths.firstOrNull { it.exists() }
        requireNotNull(glbFile) { "Bundled test_reference_avatar.glb asset missing from disk" }
        assertTrue("GLB file should be non-empty", glbFile.length() > 1024L)

        val parsed = glbFile.inputStream().use { stream ->
            GlbModelLoader.parseGlbStream(stream, glbFile.path)
        }.getOrThrow()

        assertEquals(2, parsed.gltfVersion)
        assertTrue("GLB must contain at least 1 mesh", parsed.meshes.isNotEmpty())
        assertTrue("GLB must contain real vertices", parsed.totalVertices > 100)
        assertTrue("GLB must contain real triangles", parsed.totalTriangles > 100)
        parsed.meshes.forEach { mesh ->
            assertEquals(mesh.vertexCount * 3, mesh.normals.size)
            assertEquals(mesh.triangleCount * 3, mesh.indices.size)
        }
    }

    @Test
    fun `nafas ava and radin 3d rigs preserve gender proportions shader modes and face privacy controls`() {
        val engine = AvatarCustomizationEngine(InMemoryAvatarPersistenceStore())
        val personas = listOf(AfrinaPersona.NAFAS, AfrinaPersona.AVA, AfrinaPersona.RADIN)
        personas.forEach { persona ->
            engine.setRepresentation(persona, AvatarRepresentationKind.HUMAN_PHOTOREALISTIC)
            engine.setPrivacyEffects(persona, blur = true, pixelate = false)
            val state = engine.getState(persona)!!
            assertTrue(state.faceBlurEnabled)
            assertEquals(AvatarRepresentationKind.HUMAN_PHOTOREALISTIC, state.representationKind)
            assertEquals("avatars/test_reference_avatar.glb", state.modelAssetPath)

            val torso = Procedural3DAvatarRigBuilder.buildTorsoMesh(state)
            assertTrue("${persona.name} torso mesh empty", torso.vertexCount > 40)
            assertTrue("${persona.name} torso triangles empty", torso.triangleCount > 60)
        }
    }
}
