package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.afrina.core.avatar.AvatarCustomizationEngine
import com.example.afrina.core.avatar.AvatarPosterExporter
import com.example.afrina.core.avatar.ClothingCategory
import com.example.afrina.core.avatar.InMemoryAvatarPersistenceStore
import com.example.afrina.core.avatar.PosterExportFormat
import com.example.afrina.core.avatar3d.Procedural3DAvatarRigBuilder
import com.example.afrina.core.model.AfrinaPersona
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NafasWardrobeAndPosterTest {

    @Test
    fun `nafas wardrobe includes swimwear, abaya, burqa, and Iranian manto hijab with distinct 3D geometry`() {
        val engine = AvatarCustomizationEngine(InMemoryAvatarPersistenceStore())
        val requiredIds = listOf("w-swimwear", "w-abaya", "w-burqa", "w-manto-hijab")
        val wardrobeById = engine.availableWardrobe.associateBy { it.itemId }

        requiredIds.forEach { id ->
            val item = wardrobeById[id]
            assertNotNull("Expected outfit $id to exist", item)
            assertTrue("Expected Nafas to support outfit $id", AfrinaPersona.NAFAS in item!!.targetPersonas)
        }

        // Modest outfits produce hijab/drape head cover mesh while swimwear does not
        val mantoState = engine.setOutfit(AfrinaPersona.NAFAS, wardrobeById.getValue("w-manto-hijab"))!!
        assertEquals(ClothingCategory.MODEST_AND_HIJAB, mantoState.currentOutfit.category)
        assertNotNull(Procedural3DAvatarRigBuilder.buildOutfitHeadCoverMesh(mantoState))

        val abayaState = engine.setOutfit(AfrinaPersona.NAFAS, wardrobeById.getValue("w-abaya"))!!
        assertNotNull(Procedural3DAvatarRigBuilder.buildOutfitHeadCoverMesh(abayaState))

        val burqaState = engine.setOutfit(AfrinaPersona.NAFAS, wardrobeById.getValue("w-burqa"))!!
        assertNotNull(Procedural3DAvatarRigBuilder.buildOutfitHeadCoverMesh(burqaState))

        val swimState = engine.setOutfit(AfrinaPersona.NAFAS, wardrobeById.getValue("w-swimwear"))!!
        assertEquals(ClothingCategory.SWIMWEAR, swimState.currentOutfit.category)
        assertNull(Procedural3DAvatarRigBuilder.buildOutfitHeadCoverMesh(swimState))
    }

    @Test
    fun `poster exporter creates real high-resolution PNG file in Nafas active outfit`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = AvatarCustomizationEngine(InMemoryAvatarPersistenceStore())
        val abaya = engine.availableWardrobe.first { it.itemId == "w-abaya" }
        val state = engine.setOutfit(AfrinaPersona.NAFAS, abaya)!!

        val result = AvatarPosterExporter.exportPosterPng(
            context = context,
            state = state,
            brandOrHeadline = "کالکشن جدید عبایه عربی",
            subtitleOrCta = "سفارش آنلاین",
            format = PosterExportFormat.STORY_9_16,
        )
        assertTrue(result.isSuccess)
        val poster = result.getOrThrow()
        assertTrue("Expected generated poster PNG to exist", poster.file.exists())
        assertTrue("Expected non-trivial PNG size", poster.file.length() > 2_000L)
        assertEquals(1080, poster.widthPx)
        assertEquals(1920, poster.heightPx)
        poster.file.delete()
    }
}
