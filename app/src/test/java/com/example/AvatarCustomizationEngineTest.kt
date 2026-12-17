package com.example

import com.example.afrina.core.avatar.AccessoryKind
import com.example.afrina.core.avatar.AvatarAnimationState
import com.example.afrina.core.avatar.AvatarCustomizationEngine
import com.example.afrina.core.avatar.AvatarRepresentationKind
import com.example.afrina.core.avatar.BeardStylePreset
import com.example.afrina.core.avatar.EnvironmentSceneKind
import com.example.afrina.core.avatar.HairColorPreset
import com.example.afrina.core.avatar.HairStylePreset
import com.example.afrina.core.avatar.InMemoryAvatarPersistenceStore
import com.example.afrina.core.avatar.MakeupStylePreset
import com.example.afrina.core.avatar.SkinTonePreset
import com.example.afrina.core.model.AfrinaPersona
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AvatarCustomizationEngineTest {

    @Test
    fun `three persona avatar customization supports independent identities proportions wardrobe and privacy`() {
        val store = InMemoryAvatarPersistenceStore()
        val engine = AvatarCustomizationEngine(store)

        val nafas = engine.getState(AfrinaPersona.NAFAS)
        val ava = engine.getState(AfrinaPersona.AVA)
        val radin = engine.getState(AfrinaPersona.RADIN)

        assertNotNull(nafas)
        assertNotNull(ava)
        assertNotNull(radin)

        assertEquals("Executive Poised", nafas!!.bodyProportions.buildType)
        assertEquals("Hourglass Tall", ava!!.bodyProportions.buildType)
        assertEquals("Athletic Muscular", radin!!.bodyProportions.buildType)
        assertTrue(ava.bodyProportions.waistFactor < radin.bodyProportions.waistFactor)
        assertTrue(radin.bodyProportions.shoulderWidthFactor > ava.bodyProportions.shoulderWidthFactor)

        // Wardrobe update for Ava
        val kurdiOutfit = engine.availableWardrobe.first { it.itemId == "w-kurdi" }
        val updatedAva = engine.setOutfit(AfrinaPersona.AVA, kurdiOutfit)
        assertNotNull(updatedAva)
        assertEquals("Iranian Kurdi Traditional", updatedAva!!.currentOutfit.nameEn)
        assertTrue(updatedAva.faceIdentityPreserved)

        // Human vs Cartoon switching
        val cartoonAva = engine.setRepresentation(AfrinaPersona.AVA, AvatarRepresentationKind.CARTOON_STYLIZED)
        assertEquals(AvatarRepresentationKind.CARTOON_STYLIZED, cartoonAva!!.representationKind)

        // Skin, hair, makeup, beard & animation customization
        engine.setSkinTone(AfrinaPersona.AVA, SkinTonePreset.GOLDEN_TAN)
        engine.setHair(AfrinaPersona.AVA, HairStylePreset.SLEEK_UPDO, HairColorPreset.GOLDEN_BLONDE)
        engine.setMakeupStyle(AfrinaPersona.AVA, MakeupStylePreset.CLASSIC_EDITORIAL)
        engine.setAnimationState(AfrinaPersona.AVA, AvatarAnimationState.MODELING_POSE)

        engine.setBeardStyle(AfrinaPersona.RADIN, BeardStylePreset.SHORT_BOXED)
        engine.addTattoo(AfrinaPersona.RADIN, "Geometric Lion")

        // Privacy effects on Radin
        val privateRadin = engine.setPrivacyEffects(AfrinaPersona.RADIN, blur = true, pixelate = false)
        assertTrue(privateRadin!!.faceBlurEnabled)
        assertFalse(privateRadin.facePixelationEnabled)
        assertTrue(privateRadin.faceIdentityPreserved)

        // Environment change on Nafas only
        val envUpdatedNafas = engine.setEnvironment(AfrinaPersona.NAFAS, EnvironmentSceneKind.BEACH)
        assertEquals(EnvironmentSceneKind.BEACH, envUpdatedNafas!!.activeEnvironment)
        assertEquals(EnvironmentSceneKind.GYM, engine.getState(AfrinaPersona.RADIN)!!.activeEnvironment)
    }

    @Test
    fun `avatar customization and presets persist across engine restart`() {
        val sharedStore = InMemoryAvatarPersistenceStore()
        val firstSession = AvatarCustomizationEngine(sharedStore)

        val bakhtiari = firstSession.availableWardrobe.first { it.itemId == "w-bakhtiari" }
        firstSession.setOutfit(AfrinaPersona.AVA, bakhtiari)
        firstSession.setEnvironment(AfrinaPersona.AVA, EnvironmentSceneKind.BEAUTY_SALON)
        firstSession.toggleAccessory(AfrinaPersona.AVA, AccessoryKind.CROWN_TIARA_HEADBAND)
        val savedPreset = firstSession.savePreset(AfrinaPersona.AVA, "Runway Gala")
        assertNotNull(savedPreset)

        // Change after saving preset
        firstSession.setEnvironment(AfrinaPersona.AVA, EnvironmentSceneKind.STUDIO)

        // Simulate full app restart by constructing new engine from same persistence store
        val restartedSession = AvatarCustomizationEngine(sharedStore)
        val restoredAva = restartedSession.getState(AfrinaPersona.AVA)!!
        assertEquals("w-bakhtiari", restoredAva.currentOutfit.itemId)
        assertEquals(EnvironmentSceneKind.STUDIO, restoredAva.activeEnvironment)
        assertTrue(AccessoryKind.CROWN_TIARA_HEADBAND in restoredAva.activeAccessories)

        val presetsAfterRestart = restartedSession.getPresets(AfrinaPersona.AVA)
        assertEquals(1, presetsAfterRestart.size)
        assertEquals("Runway Gala", presetsAfterRestart.first().presetName)

        // Apply saved preset and confirm environment rolls back to BEAUTY_SALON
        val applied = restartedSession.applyPreset(AfrinaPersona.AVA, presetsAfterRestart.first().presetId)!!
        assertEquals(EnvironmentSceneKind.BEAUTY_SALON, applied.activeEnvironment)
    }
}
